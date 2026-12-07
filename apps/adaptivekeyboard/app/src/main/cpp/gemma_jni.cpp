// MIT-licensed llama.cpp runtime is linked statically; no network or disk writes here.
#include <jni.h>
#include "llama.h"
#include <algorithm>
#include <cmath>
#include <chrono>
#include <deque>
#include <functional>
#include <cstdint>
#include <limits>
#include <memory>
#include <mutex>
#include <set>
#include <string>
#include <unordered_map>
#include <vector>

namespace {
constexpr int CTX = 1024, BATCH = 128, MAX_WORD_TOKENS = 8, SEQUENCES = 16;
constexpr float NEG = -1.e30f;
std::once_flag backend;
std::string bytes(JNIEnv *env, jbyteArray arr) {
    if (!arr) return {};
    std::string s(size_t(env->GetArrayLength(arr)), '\0');
    if (!s.empty()) env->GetByteArrayRegion(arr,0,jsize(s.size()),reinterpret_cast<jbyte*>(s.data()));
    return s;
}
bool nextcp(const std::string& s, size_t& pos, uint32_t& cp) {
    if(pos>=s.size()) return false;
    unsigned char a=s[pos++]; cp=a;
    if(a<128)return true;
    int n = (a>=0xc2&&a<=0xdf)?1:(a>=0xe0&&a<=0xef)?2:(a>=0xf0&&a<=0xf4)?3:-1;
    if(n<0 || pos+size_t(n)>s.size())return false;
    cp=a&((1u<<(6-n))-1);
    for(int i=0;i<n;++i){unsigned char v=s[pos++];if((v&0xc0)!=0x80)return false;cp=(cp<<6)|(v&63);}
    return cp<=0x10ffff && !(cp>=0xd800&&cp<=0xdfff);
}
void appendcp(std::string& s,uint32_t c) {
    if(c<128)s+=char(c);
    else if(c<0x800){s+=char(0xc0|(c>>6));s+=char(0x80|(c&63));}
    else if(c<0x10000){s+=char(0xe0|(c>>12));s+=char(0x80|((c>>6)&63));s+=char(0x80|(c&63));}
    else{s+=char(0xf0|(c>>18));s+=char(0x80|((c>>12)&63));s+=char(0x80|((c>>6)&63));s+=char(0x80|(c&63));}
}
std::string fold(const std::string& s) {
    std::string out;size_t i=0;uint32_t c;
    while(i<s.size()){if(!nextcp(s,i,c))return {};
        if((c>='A'&&c<='Z')||(c>=0xc0&&c<=0xde&&c!=0xd7))c+=32;
        else if(c==0x1e9e)c=0xdf;else if(c==0x2019)c='\'';
        appendcp(out,c);}
    return out;
}
bool begins(const std::string& a,const std::string& b){return a.size()>=b.size()&&a.compare(0,b.size(),b)==0;}
bool compatible(const std::string& a,const std::string& b){return begins(a,b)||begins(b,a);}
bool letter(uint32_t c){return (c>='A'&&c<='Z')||(c>='a'&&c<='z')||(c>=0xc0&&c<=0x24f&&c!=0xd7&&c!=0xf7)||c==0x1e9e;}
bool wordchars(const std::string& s,bool first) {
    if(s.empty()||s.size()>180)return false;
    size_t i=0;uint32_t c;bool initial=first;
    while(i<s.size()){if(!nextcp(s,i,c))return false;
        if(!letter(c)&&!(c>='0'&&c<='9')&&!(c>=0x300&&c<=0x36f)&&
           !( !initial && (c=='\''||c==0x2019||c=='-')))return false;
        if(initial&&!letter(c)&&!(c>='0'&&c<='9'))return false;
        initial=false;}
    return true;
}
bool completeword(const std::string& s) {
    if(!wordchars(s,true))return false;
    size_t i=0;uint32_t c=0;
    while(i<s.size())if(!nextcp(s,i,c))return false;
    return c!='\''&&c!=0x2019&&c!='-';
}
bool boundary(const std::string& s) {
    size_t i=0;uint32_t c;
    if(!nextcp(s,i,c))return false;
    return c==' '||c=='\n'||c=='\r'||c=='\t'||c==0xa0||
        c=='.'||c==','||c=='!'||c=='?'||c==':'||c==';'||c==')'||c=='('||
        c==']'||c=='['||c=='"'||c=='/'||c==0x2026||c==0x2013||c==0x2014||
        c==0x201c||c==0x201d||c==0xbb||c==0xab;
}
// Punctuation and common Unicode symbol runs, never whitespace or mixed
// lexical tokens. Java validates the full Unicode category before display.
bool symbolrun(const std::string& s) {
    size_t i=0;uint32_t c=0;int count=0;bool mark=false;
    while(i<s.size()){
        if(!nextcp(s,i,c)||++count>12)return false;
        bool punctuation=(c>=33&&c<=47)||(c>=58&&c<=64)||(c>=91&&c<=96)||(c>=123&&c<=126)||
            (c>=0x2010&&c<=0x2027)||(c>=0x2030&&c<=0x205e)||
            (c>=0x20a0&&c<=0x20cf)||(c>=0x2190&&c<=0x22ff)||
            (c>=0x2600&&c<=0x27bf)||(c>=0x1f300&&c<=0x1faff)||
            c==0xa1||c==0xbf||c==0xa7||c==0xab||c==0xbb||c==0xb0||c==0xd7||c==0xf7;
        if(punctuation)mark=true;
        else if(c!=0xfe0f&&c!=0xfe0e&&c!=0x200d)return false;
    }
    return mark;
}
bool naturalSymbol(const std::string& s){
    if(!symbolrun(s))return false;
    size_t i=0;uint32_t c=0,first=0;int n=0;bool same=true,expressive=true;
    while(i<s.size()){
        if(!nextcp(s,i,c))return false;
        if(n++==0)first=c;
        else if(c!=first)same=false;
        if(c!='?'&&c!='!'&&c!='.'&&c!=0x2026)expressive=false;
    }
    return n==1||same||expressive;
}
struct Piece {
    std::string raw, word, lower;
    bool starts=false, cont=false, bound=false, eog=false;
};
struct Pick {int id;float score;};
struct Result {std::string word;float score;bool supplied=false;};
using Clock=std::chrono::steady_clock;
int64_t elapsed_ns(Clock::time_point start){
    return std::chrono::duration_cast<std::chrono::nanoseconds>(Clock::now()-start).count();
}
struct Metrics {
    int64_t prepare=0, select=0, decode=0, rank=0, total=0;
    int64_t promptTokens=0, reusedTokens=0, branchBatches=0, branchTokens=0, cacheHits=0, pruned=0;
    int64_t values[11];
    const int64_t* array(){
        values[0]=prepare;values[1]=select;values[2]=decode;values[3]=rank;values[4]=total;
        values[5]=promptTokens;values[6]=reusedTokens;values[7]=branchBatches;
        values[8]=branchTokens;values[9]=cacheHits;values[10]=pruned;
        return values;
    }
};
struct OpenTrace { int seed; std::string fragment,word; float score; };
struct Engine {
    llama_model *model=nullptr;llama_context *ctx=nullptr;
    const llama_vocab *vocab=nullptr;
    std::vector<Piece> pieces;
    std::vector<int> initial, continuations, boundaries, symbolTokens;
    std::vector<llama_token> cached;
    std::vector<float> logits;
    // Ephemeral, bounded word-path cache. Never persisted, scoped to the
    // exact model prompt and the current editor epoch.
    int optimization=2;
    int prefillChunk=32;
    void configurePrefill(int n){prefillChunk=std::clamp(n,8,BATCH);clear();}
    Metrics metrics{};
    std::string tracePrompt;
    std::deque<OpenTrace> openTrace;
    std::deque<Result> fixedTrace;
    void clearTrace(){openTrace.clear();fixedTrace.clear();tracePrompt.clear();}
    void configure(int mode){optimization=std::clamp(mode,0,2);clear();}
    void rememberOpen(int seed,const std::string& fragment,const std::string& word,float score){
        if(optimization<2||!std::isfinite(score)||!completeword(word))return;
        if(openTrace.size()>=128)openTrace.pop_front();
        openTrace.push_back({seed,fragment,word,score});
    }
    void rememberFixed(const std::string& word,float score){
        if(optimization<2||!std::isfinite(score)||!completeword(word))return;
        if(fixedTrace.size()>=64)fixedTrace.pop_front();
        fixedTrace.push_back({word,score,true});
    }
    ~Engine(){if(ctx)llama_free(ctx);if(model)llama_model_free(model);}
    std::vector<llama_token> tokenize(const std::string& s,bool special) {
        std::vector<llama_token> v(s.size()+16);
        int n=llama_tokenize(vocab,s.data(),int(s.size()),v.data(),int(v.size()),special,false);
        if(n<0){v.resize(size_t(-n));n=llama_tokenize(vocab,s.data(),int(s.size()),v.data(),int(v.size()),special,false);}
        if(n<0)return {};v.resize(size_t(n));return v;
    }
    bool open(const std::string& path,int threads) {
        std::call_once(backend,[]{llama_backend_init();});
        auto mp=llama_model_default_params();mp.n_gpu_layers=0;mp.use_mmap=true;
        model=llama_model_load_from_file(path.c_str(),mp);if(!model)return false;
        vocab=llama_model_get_vocab(model);
        auto cp=llama_context_default_params();
        cp.n_ctx=1536;cp.n_batch=BATCH;cp.n_ubatch=64;cp.n_seq_max=SEQUENCES;cp.kv_unified=true;
        cp.n_threads=threads;cp.n_threads_batch=threads;cp.swa_full=true;
        cp.offload_kqv=false;cp.op_offload=false;cp.no_perf=true;
        ctx=llama_init_from_model(model,cp);if(!ctx)return false;
        int n=llama_vocab_n_tokens(vocab);pieces.resize(n);logits.resize(n);
        for(int id=0;id<n;++id){
            char tmp[256];int k=llama_token_to_piece(vocab,id,tmp,sizeof(tmp),0,false);
            std::string raw;
            if(k>=0)raw.assign(tmp,k);
            else if(k>-4096){raw.resize(-k);int q=llama_token_to_piece(vocab,id,raw.data(),int(raw.size()),0,false);if(q<0)raw.clear();else raw.resize(q);}
            Piece& p=pieces[id];p.raw=raw;p.eog=llama_vocab_is_eog(vocab,id);
            p.bound=p.eog||boundary(raw);
            p.starts=raw.size()>1&&raw[0]==' '&&wordchars(raw.substr(1),true);
            p.cont=wordchars(raw,false);
            if(p.starts){p.word=raw.substr(1);p.lower=fold(p.word);initial.push_back(id);}
            else if(p.cont){p.word=raw;p.lower=fold(raw);}
            if(p.cont)continuations.push_back(id);
            if(p.bound)boundaries.push_back(id);
            if(!p.eog&&symbolrun(raw))symbolTokens.push_back(id);
        }
        return true;
    }
    void clear(){llama_memory_clear(llama_get_memory(ctx),false);cached.clear();clearTrace();}
    bool trim(int n){
        if(!llama_memory_seq_rm(llama_get_memory(ctx),0,n,-1)){clear();return false;}
        return true;
    }
    bool decode(const llama_token* t,int n,int pos,bool all=false){
        llama_batch batch=llama_batch_init(n,0,1);batch.n_tokens=n;
        for(int i=0;i<n;++i){batch.token[i]=t[i];batch.pos[i]=pos+i;batch.n_seq_id[i]=1;
            batch.seq_id[i][0]=0;batch.logits[i]=all||i==n-1;}
        int rc=llama_decode(ctx,batch);llama_batch_free(batch);
        if(rc!=0){clear();return false;}return true;
    }
    bool prepare(const std::string& prompt,const std::function<bool()>& current) {
        if(!current())return false;
        auto t=tokenize(prompt,true);
        if(t.empty())t.push_back(llama_vocab_bos(vocab));
        if(t.size()>CTX-MAX_WORD_TOKENS-8)return false;
        size_t same=0;while(same<t.size()&&same<cached.size()&&t[same]==cached[same])++same;
        metrics.promptTokens=int64_t(t.size());
        metrics.reusedTokens=int64_t(same);
        if(same==t.size()&&same==cached.size())return true; // retained copy of base logits
        // Refresh logits even if the new prompt is a strict prefix of the old one.
        if(same==t.size()&&same>0)--same;
        // A cancelled request must not keep an incoherent hybrid state.
        // Before the first mutation, leave the original complete prefix alone.
        if(!current())return false;
        bool reusable=(same==cached.size()&&!cached.empty());
        if(!trim(int(same))){same=0;reusable=false;}
        metrics.reusedTokens=int64_t(same);
        // Keep the exact, fully computed prefix and its last-token logits
        // after every successful chunk. The next request can resume it when
        // the prompt tokens actually match. An obsolete request is never
        // allowed to enter the candidate branch calculation.
        for(size_t i=same;i<t.size();){
            if(!current()){if(!reusable)clear();return false;}
            int k=int(std::min<size_t>(prefillChunk,t.size()-i));
            if(!decode(t.data()+i,k,int(i)))return false;
            i+=k;
            const float* l=llama_get_logits_ith(ctx,-1);
            if(!l){clear();return false;}
            std::copy(l,l+pieces.size(),logits.begin());
            cached.assign(t.begin(),t.begin()+i);
            reusable=true;
            if(!current())return false;
        }
        return true;
    }
    double normalizer(const float* l) const {
        float max=*std::max_element(l,l+pieces.size());
        double sum=0;for(size_t i=0;i<pieces.size();++i)sum+=std::exp(double(l[i]-max));
        return max+std::log(sum);
    }
    float boundary_logprob(const float* l,double norm) const {
        float mx=NEG;for(int id:boundaries)mx=std::max(mx,l[id]);
        if(mx==NEG)return NEG;
        double sum=0;for(int id:boundaries)sum+=std::exp(double(l[id]-mx));
        return float(mx+std::log(sum)-norm);
    }
    bool keepword(std::vector<Result>& out,const std::string& word,float score,bool supplied=false) const {
        if(!completeword(word)||!std::isfinite(score))return false;
        auto lower=fold(word);
        for(auto& x:out)if(fold(x.word)==lower){
            x.supplied=x.supplied||supplied;if(score>x.score){x.word=word;x.score=score;}
            return true;
        }
        out.push_back({word,score,supplied});return true;
    }
    struct Branch {
        int seq;llama_token next;std::string word;float score;
        std::vector<llama_token> fixed;int depth=0;int seed=-1;bool symbol=false;
    };
    // Parallel continuations share the *same* cached sentence KV cells.
    // The first step batches all candidates; subsequent steps batch only
    // unfinished words. No independent prompt processing or EOS-forcing loop.
    // The accumulated token log-probability is an upper bound on the final
    // complete-word score. A lower-bound cutoff can only discard a word
    // that the original top-limit/floor filter would reject. Never prune
    // a fixed lexical candidate or an open path that could equal one.
    bool discard(const Branch& b,const std::vector<Result>& out,
                 const std::vector<std::string>& protectedWords,int limit)const{
        if(optimization<1||!b.fixed.empty()||out.empty())return false;
        const auto lower=fold(b.word);
        for(const auto& w:protectedWords)if(begins(w,lower))return false;
        float best=NEG;
        int higher=0;
        for(const auto& r:out){
            best=std::max(best,r.score);
            if(r.score>b.score+0.0001f)++higher;
        }
        // A newly discovered better word only raises the probability floor.
        return higher>=limit || b.score+0.0001f<std::max(-24.f,best-9.f);
    }
    bool decode_branches(std::vector<Branch>& active,const std::string& fragment,
                         std::vector<Result>& out,const std::vector<std::string>& protectedWords,int limit,
                         const std::function<bool()>& current,std::vector<Result>& symbolOut){
        const int base=int(cached.size());
        auto memory=llama_get_memory(ctx);
        for(auto& b:active)llama_memory_seq_cp(memory,0,b.seq,0,base);
        for(int step=0;step<MAX_WORD_TOKENS&&!active.empty();++step){
            // A newer revision may arrive during a CPU batch. Keep the
            // completed prompt but remove every abandoned branch sequence.
            if(!current()){
                for(const auto& b:active)llama_memory_seq_rm(memory,b.seq,-1,-1);
                return false;
            }
            auto stage=Clock::now();
            if(optimization>0){
                auto end=std::remove_if(active.begin(),active.end(),[&](const Branch& b){
                    if(!discard(b,out,protectedWords,limit))return false;
                    llama_memory_seq_rm(memory,b.seq,-1,-1);++metrics.pruned;return true;
                });
                active.erase(end,active.end());
            }
            metrics.rank+=elapsed_ns(stage);
            if(active.empty())break;
            stage=Clock::now();
            llama_batch batch=llama_batch_init(int(active.size()),0,1);
            batch.n_tokens=int(active.size());
            for(int i=0;i<batch.n_tokens;++i){
                auto& b=active[i];batch.token[i]=b.next;batch.pos[i]=base+b.depth;
                batch.n_seq_id[i]=1;batch.seq_id[i][0]=b.seq;batch.logits[i]=1;
            }
            int rc=llama_decode(ctx,batch);llama_batch_free(batch);
            metrics.decode+=elapsed_ns(stage);
            ++metrics.branchBatches;metrics.branchTokens+=int64_t(active.size());
            if(rc!=0){clear();return false;}
            if(!current()){
                for(const auto& b:active)llama_memory_seq_rm(memory,b.seq,-1,-1);
                return false;
            }
            stage=Clock::now();
            std::vector<Branch> pending;pending.reserve(active.size());
            for(size_t i=0;i<active.size();++i){
                auto& b=active[i];const float* l=llama_get_logits_ith(ctx,int(i));
                if(!l){clear();return false;}
                double z=normalizer(l);
                const auto lower=fold(b.word);
                const bool fixed=!b.fixed.empty();
                bool done=false;
                if(fixed){
                    if(size_t(b.depth+1)<b.fixed.size()){
                        b.next=b.fixed[b.depth+1];b.score+=float(l[b.next]-z);
                    }else{
                        const float score=b.score+boundary_logprob(l,z);
                        if(b.symbol){
                            if(symbolrun(b.word)&&std::isfinite(score))
                                symbolOut.push_back({b.word,score,true});
                        }else if(keepword(out,b.word,score,true))rememberFixed(b.word,score);
                        done=true;
                    }
                }else{
                    const bool canEnd=begins(lower,fragment)&&completeword(b.word);
                    const float end=canEnd?boundary_logprob(l,z):NEG;
                    int next=-1;float value=NEG;
                    for(int j:continuations){
                        const auto& p=pieces[j];
                        if(p.eog||p.raw.empty()||b.word.size()+p.raw.size()>120)continue;
                        if(!begins(lower,fragment)&&!compatible(lower+p.lower,fragment))continue;
                        if(l[j]>value){next=j;value=l[j];}
                    }
                    if(canEnd&&(next<0||end>=float(value-z)||
                                (step==MAX_WORD_TOKENS-1&&end>-2.3f))){
                        const float score=b.score+end;
                        if(keepword(out,b.word,score))rememberOpen(b.seed,fragment,b.word,score);
                        done=true;
                    }else if(next<0||step==MAX_WORD_TOKENS-1){
                        done=true;
                    }else{
                        b.word+=pieces[next].raw;b.score+=float(value-z);b.next=llama_token(next);
                    }
                }
                if(done){llama_memory_seq_rm(memory,b.seq,-1,-1);}
                else{++b.depth;pending.push_back(std::move(b));}
            }
            active=std::move(pending);
            metrics.rank+=elapsed_ns(stage);
        }
        for(const auto& b:active)llama_memory_seq_rm(memory,b.seq,-1,-1);
        return true;
    }
    std::vector<Result> predict(const std::string& prompt,const std::string& fragment,
                                const std::vector<std::string>& candidates,int limit,
                                const std::function<bool()>& current=[](){return true;},
                                bool allowSymbols=false,const std::string& symbolPrefix="",
                                const std::vector<std::string>& marks={},bool retainSupplied=false) {
        metrics=Metrics{};
        auto totalStart=Clock::now();
        auto stage=totalStart;
        std::vector<Result> out;
        if(tracePrompt!=prompt)clearTrace();
        if(!prepare(prompt,current)){
            metrics.prepare=elapsed_ns(stage);metrics.total=elapsed_ns(totalStart);return out;
        }
        tracePrompt=prompt;
        metrics.prepare=elapsed_ns(stage);
        stage=Clock::now();
        const double z=normalizer(logits.data());
        const auto f=fold(fragment);
        const bool bare=prompt.empty();
        std::vector<Pick> picks;const auto& source=bare?continuations:initial;
        for(int id:source){const auto& p=pieces[id];
            if(p.eog||!compatible(p.lower,f)||(bare&&!wordchars(p.raw,true)))continue;
            picks.push_back({id,logits[id]});}
        size_t max=std::min<size_t>(picks.size(),size_t(std::min(10,limit+2)));
        std::partial_sort(picks.begin(),picks.begin()+max,picks.end(),
            [](auto a,auto b){return a.score>b.score;});
        std::vector<Branch> active;active.reserve(SEQUENCES-1);
        for(size_t i=0;i<max;++i){
            int id=picks[i].id;
            // Under a stricter prefix, a previously winning greedy path is
            // unchanged if its completed word still satisfies that prefix.
            // Every previously chosen token remains eligible, and stopping
            // earlier cannot become legal when the prefix gets longer.
            if(optimization>=2){
                auto it=std::find_if(openTrace.rbegin(),openTrace.rend(),[&](const OpenTrace& t){
                    return t.seed==id&&begins(f,t.fragment)&&begins(fold(t.word),f);
                });
                if(it!=openTrace.rend()){
                    keepword(out,it->word,it->score);++metrics.cacheHits;continue;
                }
            }
            active.push_back({int(active.size()+1),llama_token(id),
                bare?pieces[id].raw:pieces[id].word,float(logits[id]-z),{},0,id});
        }
        // Real lexical/learned spelling candidates use a complete token path,
        // sharing the same prompt and batched inference as new words.
        int tested=0;
        std::vector<std::string> protectedWords;
        // A candidate may later promote an open word to supplied=true, which
        // changes its floor eligibility. Conservatively protect all candidates.
        for(const auto& w:candidates)protectedWords.push_back(fold(w));
        for(const auto& w:candidates){
            if(tested>=4||active.size()>=SEQUENCES-1)break;
            if(!completeword(w))continue;
            std::string text=bare?w:" "+w;auto t=tokenize(text,false);
            if(t.empty()||t.size()>MAX_WORD_TOKENS)continue;
            std::string reconstructed;for(auto id:t)reconstructed+=pieces[id].raw;
            if(reconstructed!=text)continue;
            ++tested;
            if(optimization>=2){
                auto it=std::find_if(fixedTrace.rbegin(),fixedTrace.rend(),[&](const Result& r){return r.word==w;});
                if(it!=fixedTrace.rend()){
                    keepword(out,it->word,it->score,true);++metrics.cacheHits;continue;
                }
            }
            auto first=t[0];float score=float(logits[first]-z);
            active.push_back({int(active.size()+1),first,w,score,std::move(t),0,-1});
        }
        // Score real punctuation-only token paths in spare sequences. Word
        // candidates retain their original budget and pruning rules. A
        // learned multi-token run is scored as the exact remaining suffix.
        std::vector<Result> symbolOut;
        if(allowSymbols&&f.empty()&&!prompt.empty()){
            std::set<std::string> seen;
            int scored=0;
            auto addSymbol=[&](const std::string& full,const std::string& suffix){
                if(scored>=3||active.size()>=SEQUENCES-1||!symbolrun(full)||!symbolrun(suffix))return false;
                if(!begins(full,symbolPrefix)||full==symbolPrefix||seen.count(full))return false;
                auto tokens=tokenize(suffix,false);
                if(tokens.empty()||tokens.size()>MAX_WORD_TOKENS)return false;
                std::string reconstructed;
                for(auto id:tokens)reconstructed+=pieces[id].raw;
                if(reconstructed!=suffix)return false;
                auto first=tokens[0];float score=float(logits[first]-z);
                active.push_back({int(active.size()+1),first,full,score,std::move(tokens),0,-1,true});
                seen.insert(full);++scored;return true;
            };
            // At least one chance for the user's previously observed mark
            // (including long mixed runs) before selecting open model marks.
            for(const auto& mark:marks){
                if(!begins(mark,symbolPrefix)||mark==symbolPrefix)continue;
                if(addSymbol(mark,mark.substr(symbolPrefix.size())))break;
            }
            std::vector<Pick> markPicks;
            for(int id:symbolTokens){
                const auto& suffix=pieces[id].raw;
                if(!naturalSymbol(symbolPrefix+suffix))continue;
                markPicks.push_back({id,logits[id]});
            }
            auto maxMarks=std::min<size_t>(markPicks.size(),12);
            std::partial_sort(markPicks.begin(),markPicks.begin()+maxMarks,markPicks.end(),
                [](const Pick& a,const Pick& b){return a.score>b.score;});
            for(size_t i=0;i<maxMarks&&scored<3;++i){
                const auto& suffix=pieces[markPicks[i].id].raw;
                addSymbol(symbolPrefix+suffix,suffix);
            }
        }
        metrics.select=elapsed_ns(stage);
        if(!current()||!decode_branches(active,f,out,protectedWords,limit,current,symbolOut)){metrics.total=elapsed_ns(totalStart);return {};}
        stage=Clock::now();
        std::sort(out.begin(),out.end(),[](const auto& a,const auto& b){return a.score>b.score;});
        // Don't force bizarre continuations simply because six slots exist.
        // Confirmed history is independent; real spelling candidates remain
        // eligible. Low-probability open words are replaced by ordinary
        // evidence-backed fallbacks, not by arbitrary generated strings.
        if(!out.empty()){
            float floor=std::max(-24.f,out.front().score-9.f);
            out.erase(std::remove_if(out.begin(),out.end(),[&](const auto& v){
                return !v.supplied&&v.score<floor;
            }),out.end());
        }
        if(out.size()>size_t(limit)){
            std::vector<Result> extra;
            if(retainSupplied)
                for(size_t i=size_t(limit);i<out.size();++i)
                    if(out[i].supplied)extra.push_back(out[i]);
            out.resize(limit);
            out.insert(out.end(),extra.begin(),extra.end());
        }
        // Return independently scored symbols for final mixed-token ranking.
        // They do not consume the original six-word decoder result budget.
        out.insert(out.end(),symbolOut.begin(),symbolOut.end());
        metrics.rank+=elapsed_ns(stage);
        metrics.total=elapsed_ns(totalStart);
        return out;
    }
};
Engine* engine(jlong ptr){return reinterpret_cast<Engine*>(static_cast<intptr_t>(ptr));}
jobjectArray output(JNIEnv* env,const std::vector<Result>& words){
    jclass ba=env->FindClass("[B");auto arr=env->NewObjectArray(jsize(words.size()),ba,nullptr);
    for(size_t i=0;i<words.size();++i){std::string value=words[i].word+"\t"+std::to_string(words[i].score);
        auto bytes=env->NewByteArray(jsize(value.size()));env->SetByteArrayRegion(bytes,0,jsize(value.size()),reinterpret_cast<const jbyte*>(value.data()));
        env->SetObjectArrayElement(arr,jsize(i),bytes);env->DeleteLocalRef(bytes);}
    return arr;
}
}
extern "C" JNIEXPORT jlong JNICALL Java_com_hans_android_adaptivekeyboard_GemmaEngine_nativeOpen(JNIEnv* env,jclass,jbyteArray path,jint threads){
    try{auto p=std::make_unique<Engine>();if(!p->open(bytes(env,path),std::clamp(int(threads),1,4)))return 0;return jlong(reinterpret_cast<intptr_t>(p.release()));}catch(...){return 0;}
}
extern "C" JNIEXPORT jobjectArray JNICALL Java_com_hans_android_adaptivekeyboard_GemmaEngine_nativePredict(JNIEnv* env,jclass,jlong ptr,jbyteArray prompt,jbyteArray fragment,jobjectArray candidates,jint limit){
    try{auto p=engine(ptr);if(!p)return output(env,{});
        std::vector<std::string> cs;if(candidates)for(int i=0;i<env->GetArrayLength(candidates)&&i<16;++i){auto item=(jbyteArray)env->GetObjectArrayElement(candidates,i);cs.push_back(bytes(env,item));env->DeleteLocalRef(item);}
        return output(env,p->predict(bytes(env,prompt),bytes(env,fragment),cs,std::clamp(int(limit),1,12)));
    }catch(...){if(engine(ptr))engine(ptr)->clear();return output(env,{});}
}
extern "C" JNIEXPORT void JNICALL Java_com_hans_android_adaptivekeyboard_GemmaEngine_nativeClear(JNIEnv*,jclass,jlong ptr){if(engine(ptr))engine(ptr)->clear();}
extern "C" JNIEXPORT void JNICALL Java_com_hans_android_adaptivekeyboard_GemmaEngine_nativeClose(JNIEnv*,jclass,jlong ptr){delete engine(ptr);}

extern "C" JNIEXPORT void JNICALL Java_com_hans_android_adaptivekeyboard_GemmaEngine_nativeConfigure(JNIEnv*,jclass,jlong ptr,jint mode){
    if(engine(ptr))engine(ptr)->configure(mode);
}
extern "C" JNIEXPORT jlongArray JNICALL Java_com_hans_android_adaptivekeyboard_GemmaEngine_nativeMetrics(JNIEnv* env,jclass,jlong ptr){
    jlongArray a=env->NewLongArray(11);
    if(engine(ptr)&&a){
        auto v=engine(ptr)->metrics.array();
        jlong values[11];for(int i=0;i<11;++i)values[i]=jlong(v[i]);
        env->SetLongArrayRegion(a,0,11,values);
    }
    return a;
}

extern "C" JNIEXPORT jobjectArray JNICALL Java_com_hans_android_adaptivekeyboard_GemmaEngine_nativePredictCancelable(JNIEnv* env,jclass,jlong ptr,jbyteArray prompt,jbyteArray fragment,jobjectArray candidates,jint limit,jobject supplier){
    try{
        auto p=engine(ptr);if(!p||!supplier)return output(env,{});
        jclass cls=env->GetObjectClass(supplier);
        jmethodID method=env->GetMethodID(cls,"getAsBoolean","()Z");
        env->DeleteLocalRef(cls);
        if(!method)return nullptr;
        // Only the calling Java inference thread checks this predicate.
        // Neither the Java object nor JNIEnv survives this native call.
        auto current=[&](){return !env->ExceptionCheck() && env->CallBooleanMethod(supplier,method)==JNI_TRUE && !env->ExceptionCheck();};
        std::vector<std::string> cs;
        if(candidates)for(int i=0;i<env->GetArrayLength(candidates)&&i<16;++i){
            auto item=(jbyteArray)env->GetObjectArrayElement(candidates,i);
            cs.push_back(bytes(env,item));env->DeleteLocalRef(item);
        }
        auto words=p->predict(bytes(env,prompt),bytes(env,fragment),cs,std::clamp(int(limit),1,12),current);
        if(env->ExceptionCheck())return nullptr;
        return output(env,words);
    }catch(...){if(engine(ptr))engine(ptr)->clear();return env->ExceptionCheck()?nullptr:output(env,{});}
}

extern "C" JNIEXPORT void JNICALL Java_com_hans_android_adaptivekeyboard_GemmaEngine_nativeConfigurePrefill(JNIEnv*,jclass,jlong ptr,jint chunk){
    if(engine(ptr))engine(ptr)->configurePrefill(int(chunk));
}

extern "C" JNIEXPORT jobjectArray JNICALL Java_com_hans_android_adaptivekeyboard_GemmaEngine_nativePredictTokens(JNIEnv* env,jclass,jlong ptr,jbyteArray prompt,jbyteArray fragment,jobjectArray candidates,jbyteArray symbolPrefix,jobjectArray marks,jint limit,jobject supplier){
    try{
        auto p=engine(ptr);if(!p||!supplier)return output(env,{});
        jclass cls=env->GetObjectClass(supplier);
        jmethodID method=env->GetMethodID(cls,"getAsBoolean","()Z");
        env->DeleteLocalRef(cls);
        if(!method)return nullptr;
        auto current=[&](){return !env->ExceptionCheck()&&env->CallBooleanMethod(supplier,method)==JNI_TRUE&&!env->ExceptionCheck();};
        auto read=[&](jobjectArray items){
            std::vector<std::string> v;
            if(items)for(int i=0;i<env->GetArrayLength(items)&&i<16;++i){
                auto item=(jbyteArray)env->GetObjectArrayElement(items,i);
                v.push_back(bytes(env,item));env->DeleteLocalRef(item);
            }
            return v;
        };
        auto words=p->predict(bytes(env,prompt),bytes(env,fragment),read(candidates),
            std::clamp(int(limit),1,12),current,true,bytes(env,symbolPrefix),read(marks));
        if(env->ExceptionCheck())return nullptr;
        return output(env,words);
    }catch(...){if(engine(ptr))engine(ptr)->clear();return env->ExceptionCheck()?nullptr:output(env,{});}
}

extern "C" JNIEXPORT jobjectArray JNICALL Java_com_hans_android_adaptivekeyboard_GemmaEngine_nativePredictAuthored(JNIEnv* env,jclass,jlong ptr,jbyteArray prompt,jbyteArray fragment,jobjectArray candidates,jbyteArray symbolPrefix,jobjectArray marks,jint limit,jboolean allowSymbols,jobject supplier){
    try{
        auto p=engine(ptr);if(!p||!supplier)return output(env,{});
        jclass cls=env->GetObjectClass(supplier);
        jmethodID method=env->GetMethodID(cls,"getAsBoolean","()Z");
        env->DeleteLocalRef(cls);
        if(!method)return nullptr;
        auto current=[&](){return !env->ExceptionCheck()&&env->CallBooleanMethod(supplier,method)==JNI_TRUE&&!env->ExceptionCheck();};
        auto read=[&](jobjectArray items){
            std::vector<std::string> v;
            if(items)for(int i=0;i<env->GetArrayLength(items)&&i<16;++i){
                auto item=(jbyteArray)env->GetObjectArrayElement(items,i);
                v.push_back(bytes(env,item));env->DeleteLocalRef(item);
            }
            return v;
        };
        auto words=p->predict(bytes(env,prompt),bytes(env,fragment),read(candidates),
            std::clamp(int(limit),1,12),current,allowSymbols==JNI_TRUE,bytes(env,symbolPrefix),read(marks),true);
        if(env->ExceptionCheck())return nullptr;
        return output(env,words);
    }catch(...){if(engine(ptr))engine(ptr)->clear();return env->ExceptionCheck()?nullptr:output(env,{});}
}
