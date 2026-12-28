#include "takeover_engine.h"

#include <jni.h>
#include <string>
#include <vector>

using namespace xgesture::takeover;

extern "C" {

JNIEXPORT jlong JNICALL
Java_com_slideindex_app_touchtakeover_service_TouchTakeoverNative_nativeBeginSession(
    JNIEnv*, jclass) {
    return static_cast<jlong>(beginSession());
}

JNIEXPORT jint JNICALL
Java_com_slideindex_app_touchtakeover_service_TouchTakeoverNative_nativeRun(
    JNIEnv* env,
    jclass,
    jobjectArray devicePaths,
    jint outFd,
    jboolean relayRequired,
    jlong session) {
    std::vector<std::string> paths;
    if (devicePaths != nullptr) {
        jsize len = env->GetArrayLength(devicePaths);
        for (jsize i = 0; i < len && i < 4; ++i) {
            auto jstr = static_cast<jstring>(env->GetObjectArrayElement(devicePaths, i));
            if (jstr != nullptr) {
                const char* utf = env->GetStringUTFChars(jstr, nullptr);
                if (utf != nullptr) {
                    paths.emplace_back(utf);
                    env->ReleaseStringUTFChars(jstr, utf);
                }
                env->DeleteLocalRef(jstr);
            }
        }
    }
    return static_cast<jint>(runSession(paths, static_cast<int>(outFd), relayRequired == JNI_TRUE, static_cast<int64_t>(session)));
}

JNIEXPORT void JNICALL
Java_com_slideindex_app_touchtakeover_service_TouchTakeoverNative_nativeStop(
    JNIEnv*, jclass) {
    stopSession();
}

JNIEXPORT jboolean JNICALL
Java_com_slideindex_app_touchtakeover_service_TouchTakeoverNative_nativeConfigureTouchGate(
    JNIEnv* env,
    jclass,
    jlong session,
    jlong configGen,
    jintArray gates,
    jint panelMinX,
    jint panelMinY,
    jint panelRangeX,
    jint panelRangeY,
    jint screenW,
    jint screenH,
    jint rotation,
    jint edgeX,
    jint edgeY) {
    if (gates == nullptr) return JNI_FALSE;
    const jsize arrLen = env->GetArrayLength(gates);
    if (arrLen % 6 != 0 || arrLen > kMaxGates * 6) return JNI_FALSE;

    jint* elems = (arrLen > 0) ? env->GetIntArrayElements(gates, nullptr) : nullptr;
    if (arrLen > 0 && elems == nullptr) return JNI_FALSE;

    TakeoverState& st = globalState();
    pthread_mutex_lock(&st.lock);
    bool ok = configureGatesLocked(
        st,
        static_cast<int64_t>(session),
        static_cast<int64_t>(configGen),
        reinterpret_cast<const int32_t*>(elems),
        static_cast<int>(arrLen / 6),
        static_cast<int32_t>(panelMinX),
        static_cast<int32_t>(panelMinY),
        static_cast<int32_t>(panelRangeX),
        static_cast<int32_t>(panelRangeY),
        static_cast<int32_t>(screenW),
        static_cast<int32_t>(screenH),
        static_cast<int32_t>(rotation),
        static_cast<int32_t>(edgeX),
        static_cast<int32_t>(edgeY));
    pthread_mutex_unlock(&st.lock);

    if (elems != nullptr) {
        env->ReleaseIntArrayElements(gates, elems, JNI_ABORT);
    }
    return ok ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jboolean JNICALL
Java_com_slideindex_app_touchtakeover_service_TouchTakeoverNative_nativeCommitTouchGate(
    JNIEnv*, jclass, jlong session, jlong ownerGen, jint flag) {
    TakeoverState& st = globalState();
    pthread_mutex_lock(&st.lock);
    bool ok = commitGateLocked(st, static_cast<int64_t>(session), static_cast<int64_t>(ownerGen), static_cast<uint32_t>(flag));
    pthread_mutex_unlock(&st.lock);
    return ok ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jboolean JNICALL
Java_com_slideindex_app_touchtakeover_service_TouchTakeoverNative_nativeReleaseTouchGate(
    JNIEnv*, jclass, jlong session, jlong ownerGen, jint expectedPointers) {
    TakeoverState& st = globalState();
    pthread_mutex_lock(&st.lock);
    bool ok = releaseGateExternalLocked(
        st, static_cast<int64_t>(session), static_cast<int64_t>(ownerGen), static_cast<int32_t>(expectedPointers));
    pthread_mutex_unlock(&st.lock);
    return ok ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jint JNICALL
Java_com_slideindex_app_touchtakeover_service_TouchTakeoverNative_nativeGetTouchGateStatus(
    JNIEnv*, jclass, jlong session, jlong ownerGen) {
    TakeoverState& st = globalState();
    pthread_mutex_lock(&st.lock);
    int32_t status = getGateStatusLocked(st, static_cast<int64_t>(session), static_cast<int64_t>(ownerGen));
    pthread_mutex_unlock(&st.lock);
    return static_cast<jint>(status);
}

JNIEXPORT jboolean JNICALL
Java_com_slideindex_app_touchtakeover_service_TouchTakeoverNative_nativeSetForwarding(
    JNIEnv*, jclass, jlong session, jlong ownerGen, jboolean forward) {
    TakeoverState& st = globalState();
    pthread_mutex_lock(&st.lock);
    bool ok = setForwardingLocked(
        st, static_cast<int64_t>(session), static_cast<int64_t>(ownerGen), forward == JNI_TRUE);
    pthread_mutex_unlock(&st.lock);
    return ok ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT void JNICALL
Java_com_slideindex_app_touchtakeover_service_TouchTakeoverNative_nativeSetRelayRegistered(
    JNIEnv*, jclass, jlong session, jboolean registered) {
    setRelayRegistered(static_cast<int64_t>(session), registered == JNI_TRUE);
}

JNIEXPORT void JNICALL
Java_com_slideindex_app_touchtakeover_service_TouchTakeoverNative_nativeSetGrabAllowed(
    JNIEnv*, jclass, jboolean allowed) {
    setGrabAllowed(allowed == JNI_TRUE);
}

JNIEXPORT jboolean JNICALL
Java_com_slideindex_app_touchtakeover_service_TouchTakeoverNative_nativeIsGrabbed(
    JNIEnv*, jclass) {
    return isGrabbed() ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jboolean JNICALL
Java_com_slideindex_app_touchtakeover_service_TouchTakeoverNative_nativeOwnerCurrent(
    JNIEnv*, jclass, jlong session, jlong ownerGen) {
    TakeoverState& st = globalState();
    pthread_mutex_lock(&st.lock);
    bool ok = ownerCurrentLocked(st, static_cast<int64_t>(session), static_cast<int64_t>(ownerGen));
    pthread_mutex_unlock(&st.lock);
    return ok ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT void JNICALL
Java_com_slideindex_app_touchtakeover_service_TouchTakeoverNative_nativeAckConsumer(
    JNIEnv*, jclass, jlong session, jlong ownerGen, jlong checkpoint) {
    ackConsumer(static_cast<int64_t>(session), static_cast<int64_t>(ownerGen), static_cast<int64_t>(checkpoint));
}

JNIEXPORT void JNICALL
Java_com_slideindex_app_touchtakeover_service_TouchTakeoverNative_nativeFailConsumer(
    JNIEnv*, jclass, jlong session, jlong ownerGen) {
    failConsumer(static_cast<int64_t>(session), static_cast<int64_t>(ownerGen));
}

JNIEXPORT jint JNICALL
Java_com_slideindex_app_touchtakeover_service_TouchTakeoverNative_nativePrepareInputCancellation(
    JNIEnv*, jclass, jlong session, jlong ownerGen) {
    TakeoverState& st = globalState();
    pthread_mutex_lock(&st.lock);
    int32_t res = prepareInputCancellationLocked(st, static_cast<int64_t>(session), static_cast<int64_t>(ownerGen));
    pthread_mutex_unlock(&st.lock);
    return static_cast<jint>(res);
}

JNIEXPORT jboolean JNICALL
Java_com_slideindex_app_touchtakeover_service_TouchTakeoverNative_nativeCancelForwardedTouch(
    JNIEnv*, jclass, jlong session, jlong ownerGen) {
    TakeoverState& st = globalState();
    pthread_mutex_lock(&st.lock);
    bool ok = cancelForwardedTouchLocked(st, static_cast<int64_t>(session), static_cast<int64_t>(ownerGen));
    pthread_mutex_unlock(&st.lock);
    return ok ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jstring JNICALL
Java_com_slideindex_app_touchtakeover_service_TouchTakeoverNative_nativeGetDiagnostics(
    JNIEnv* env, jclass) {
    std::string diag = getDiagnosticsString();
    return env->NewStringUTF(diag.c_str());
}

}  // extern "C"
