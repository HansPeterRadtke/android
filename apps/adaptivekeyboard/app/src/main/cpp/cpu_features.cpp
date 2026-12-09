#include <jni.h>
#if defined(__aarch64__)
#include <sys/auxv.h>
#include <asm/hwcap.h>
#endif

// This tiny library always uses baseline ISA instructions. Do not query
// CPU features by executing an instruction that could cause SIGILL.
extern "C" JNIEXPORT jboolean JNICALL Java_com_hans_android_adaptivekeyboard_GemmaEngine_nativeArmDotprod(JNIEnv*,jclass){
#if defined(__aarch64__) && defined(HWCAP_ASIMDDP)
    return (getauxval(AT_HWCAP)&HWCAP_ASIMDDP)!=0 ? JNI_TRUE : JNI_FALSE;
#else
    return JNI_FALSE;
#endif
}
