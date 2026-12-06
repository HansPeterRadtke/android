#!/usr/bin/env python3
"""Aggregate public Tatoeba English skip-gram associations for an offline keyboard.

Input: the official CC BY 2.0 FR eng_sentences.tsv.bz2 language export.
Output: a deterministic compressed, bounded, aggregated word-association table.
No raw sentences, sentence identifiers, personal text or user history are stored.

Usage: python scripts/make_sentence_associations.py eng_sentences.tsv.bz2 \
       app/src/main/assets/en_sentence_assoc.scx
"""
import bz2
from collections import Counter, defaultdict
import gzip
import heapq
import json
import math
from pathlib import Path
import re
import sys

WORDS = re.compile(r"[a-z]+(?:'[a-z]+)*")
WINDOW = 9
MAX_WORDS = 24
MAX_ASSOCIATIONS = 90
MIN_CUE_FREQ = 32
MIN_PAIR_COUNT = 2
MIN_TARGET_FREQ = 15


def stem(term):
    # Conservative inflection merging, not a dictionary of allowed answers.
    # "download", "downloaded", "downloading" share one evidence bucket.
    if len(term) >= 7 and term.endswith("ing"):
        term = term[:-3]
    elif len(term) >= 5 and term.endswith("ied"):
        term = term[:-3] + "y"
    elif len(term) >= 5 and term.endswith("ed"):
        term = term[:-2]
    elif len(term) >= 5 and term.endswith("es"):
        term = term[:-1]
    elif len(term) >= 5 and term.endswith("s") and not term.endswith("ss"):
        term = term[:-1]
    if len(term) > 4 and term[-1] == term[-2] and term[-1] not in 'aeiou':
        term = term[:-1]
    return term


def generate(source, lexicon, output):
    with lexicon.open(encoding='utf-8') as inp:
        allowed = {stem(word.lower()) for word in json.load(inp)['words'][:14000] if len(word) >= 3}
    unigram = Counter()
    pairs = Counter()
    accepted = 0
    with bz2.open(source, 'rt', encoding='utf-8', errors='replace') as stream:
        for line in stream:
            sentence = line.rsplit('\t',1)[-1].lower()
            if len(sentence)>210 or 'http' in sentence:
                continue
            text = sentence.replace('’',"'")
            words = [stem(m.group()) for m in WORDS.finditer(text)]
            if not (3 <= len(words) <= MAX_WORDS) or 'tom' in words or 'mary' in words:
                continue
            accepted += 1
            # Count a token at most once per sentence for robust association.
            unigram.update(set(word for word in words if word in allowed))
            unique = set()
            for j,word in enumerate(words):
                if word not in allowed: continue
                for i in range(max(0,j-WINDOW),j):
                    cue=words[i]
                    if cue in allowed and cue != word:
                        unique.add((cue,word))
            pairs.update(unique)
    out = defaultdict(list)
    # Smoothed positive pointwise mutual information with a count/confidence term.
    # The inclusion criteria are global corpus frequencies, not hardcoded phrases.
    for (cue,word),count in pairs.items():
        ca=unigram[cue]; cb=unigram[word]
        if ca<MIN_CUE_FREQ or cb<MIN_TARGET_FREQ or count<MIN_PAIR_COUNT: continue
        lift=count*accepted/(ca*cb)
        if lift<=1.1:continue
        score=math.log1p(count)*math.log(lift)
        out[cue].append((score,word))
    output.parent.mkdir(parents=True,exist_ok=True)
    with output.open('wb') as file:
        with gzip.GzipFile(filename='',mode='wb',fileobj=file,mtime=0,compresslevel=9) as gz:
            gz.write(b'sentence-assoc\t1\n')
            for cue in sorted(out):
                # Short stable lists for low-memory Android lookup.
                options=heapq.nlargest(MAX_ASSOCIATIONS,out[cue],key=lambda x:(x[0],x[1]))
                options.sort(key=lambda x:(-x[0],x[1]))
                if not options:continue
                row=cue+'\t'+'\t'.join(word+':'+str(round(score,3)) for score,word in options)+'\n'
                gz.write(row.encode('utf-8'))
    print('accepted_sentences',accepted,'cues',len(out),'candidate_pairs',sum(map(len,out.values())),
          'file_bytes',output.stat().st_size,flush=True)
    for cue in ('download','install','buy','new','updat'):
        print(cue,sorted(out.get(cue,[]),reverse=True)[:20],flush=True)

if __name__ == '__main__':
    if len(sys.argv)!=3:
        raise SystemExit(__doc__)
    src=Path(sys.argv[1]);out=Path(sys.argv[2])
    generate(src,Path(__file__).resolve().parent.parent/'app/src/main/assets/en_lexicon.json',out)
