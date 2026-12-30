#include "jni_common.h"
#include "org_futo_inputmethod_keyboard_ProximityInfo.h"
#include "org_futo_inputmethod_latin_BinaryDictionary.h"
#include "org_futo_inputmethod_latin_BinaryDictionaryUtils.h"
#include "org_futo_inputmethod_latin_DicTraverseSession.h"
#include "org_futo_inputmethod_latin_xlm_LanguageModel.h"
#include "defines.h"

jint JNI_OnLoad(JavaVM *vm, void *reserved) {
    JNIEnv *env = nullptr;
    if (vm->GetEnv(reinterpret_cast<void **>(&env), JNI_VERSION_1_6) != JNI_OK) return -1;
    if (!latinime::register_BinaryDictionary(env)) return -1;
    if (!latinime::register_BinaryDictionaryUtils(env)) return -1;
    if (!latinime::register_DicTraverseSession(env)) return -1;
    if (!latinime::register_ProximityInfo(env)) return -1;
    if (!latinime::register_LanguageModel(env)) return -1;
    return JNI_VERSION_1_6;
}

namespace latinime {
int registerNativeMethods(JNIEnv *env, const char *const className, const JNINativeMethod *methods,
        const int numMethods) {
    jclass clazz = env->FindClass(className);
    if (!clazz) {
        AKLOGE("Native registration unable to find class '%s'", className);
        return JNI_FALSE;
    }
    if (env->RegisterNatives(clazz, methods, numMethods) != 0) {
        AKLOGE("RegisterNatives failed for '%s'", className);
        env->DeleteLocalRef(clazz);
        return JNI_FALSE;
    }
    env->DeleteLocalRef(clazz);
    return JNI_TRUE;
}
}
