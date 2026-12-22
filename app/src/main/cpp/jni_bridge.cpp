/**
 * @file jni_bridge.cpp
 * @brief Puente entre el núcleo C++ (vtvcore) y la app Android (Kotlin + ExoPlayer).
 *
 * - NativeCore (Kotlin) → C++: start, stop, remoteUrls, lastError y los avisos del
 *   reproductor (onPlayerState, onPlayerVolume).
 * - C++ → Kotlin: JniPlayer implementa vtv::IPlayer llamando a PlayerBridge
 *   (load, play, pause, stop, seek, setVolume, setMute, position, duration).
 *
 * El núcleo llama a JniPlayer desde su propio hilo; ese hilo se registra en la JVM
 * la primera vez y se desregistra al terminar (thread_local).
 */
#include <jni.h>

#ifdef __ANDROID__
#  include <android/log.h>
#endif

#include "vtvcore/core.h"
#include "vtvcore/json.h"
#include "vtvcore/log.h"
#include "vtvcore/net.h"
#include "vtvcore/player.h"
#include "vtvcore/util.h"

#include <atomic>
#include <cstdarg>
#include <memory>
#include <mutex>
#include <string>
#include <vector>

namespace {

JavaVM* g_vm = nullptr;

// -----------------------------------------------------------------------------
// JNIEnv por hilo
// -----------------------------------------------------------------------------
struct ThreadEnv {
    JNIEnv* env = nullptr;
    bool attached = false;
    ~ThreadEnv()
    {
        if (attached && g_vm) g_vm->DetachCurrentThread();
    }
};

JNIEnv* currentEnv()
{
    thread_local ThreadEnv te;
    if (te.env) return te.env;
    if (!g_vm) return nullptr;
    JNIEnv* e = nullptr;
    if (g_vm->GetEnv(reinterpret_cast<void**>(&e), JNI_VERSION_1_6) == JNI_OK) {
        te.env = e;
        return e;
    }
#ifdef __ANDROID__
    if (g_vm->AttachCurrentThread(&e, nullptr) == JNI_OK) {
#else
    if (g_vm->AttachCurrentThread(reinterpret_cast<void**>(&e), nullptr) == JNI_OK) {
#endif
        te.env = e;
        te.attached = true;
    }
    return e;
}

void clearException(JNIEnv* e)
{
    if (e && e->ExceptionCheck()) {
        e->ExceptionDescribe();
        e->ExceptionClear();
    }
}

/// UTF-8 → String de Java (NewStringUTF no admite caracteres fuera del plano básico, como los emoji).
jstring toJString(JNIEnv* e, const std::string& s)
{
    std::u16string u;
    u.reserve(s.size());
    for (size_t i = 0; i < s.size();) {
        const unsigned char c = static_cast<unsigned char>(s[i]);
        uint32_t cp = 0xFFFD;
        size_t n = 1;
        if (c < 0x80) { cp = c; }
        else if ((c >> 5) == 0x6 && i + 1 < s.size()) { cp = ((c & 0x1Fu) << 6) | (s[i + 1] & 0x3Fu); n = 2; }
        else if ((c >> 4) == 0xE && i + 2 < s.size()) { cp = ((c & 0x0Fu) << 12) | ((s[i + 1] & 0x3Fu) << 6) | (s[i + 2] & 0x3Fu); n = 3; }
        else if ((c >> 3) == 0x1E && i + 3 < s.size()) {
            cp = ((c & 0x07u) << 18) | ((s[i + 1] & 0x3Fu) << 12) | ((s[i + 2] & 0x3Fu) << 6) | (s[i + 3] & 0x3Fu);
            n = 4;
        }
        i += n;
        if (cp >= 0x10000) {
            cp -= 0x10000;
            u += static_cast<char16_t>(0xD800 + (cp >> 10));
            u += static_cast<char16_t>(0xDC00 + (cp & 0x3FF));
        } else {
            u += static_cast<char16_t>(cp);
        }
    }
    return e->NewString(reinterpret_cast<const jchar*>(u.data()), static_cast<jsize>(u.size()));
}

/// String de Java → UTF-8 estándar. GetStringUTFChars devuelve "UTF-8 modificado"
/// (los emoji salen como pares sustitutos), que no es válido en XML ni en JSON.
std::string fromJString(JNIEnv* e, jstring s)
{
    if (!s) return {};
    const jsize len = e->GetStringLength(s);
    const jchar* c = e->GetStringChars(s, nullptr);
    if (!c) return {};
    std::string r;
    r.reserve(static_cast<size_t>(len));
    for (jsize i = 0; i < len; ++i) {
        uint32_t cp = c[i];
        if (cp >= 0xD800 && cp <= 0xDBFF && i + 1 < len && c[i + 1] >= 0xDC00 && c[i + 1] <= 0xDFFF) {
            cp = 0x10000 + ((cp - 0xD800) << 10) + (c[i + 1] - 0xDC00u);
            ++i;
        } else if (cp >= 0xD800 && cp <= 0xDFFF) {
            cp = 0xFFFD; // sustituto suelto
        }
        vtv::util::appendUtf8(r, cp);
    }
    e->ReleaseStringChars(s, c);
    return r;
}

// -----------------------------------------------------------------------------
// Reproductor: llama a PlayerBridge (Kotlin)
// -----------------------------------------------------------------------------
class JniPlayer : public vtv::IPlayer {
public:
    JniPlayer(JNIEnv* e, jobject bridge)
    {
        bridge_ = e->NewGlobalRef(bridge);
        jclass c = e->GetObjectClass(bridge);
        mLoad_ = e->GetMethodID(c, "load", "(Ljava/lang/String;Ljava/lang/String;Ljava/lang/String;IZ[Ljava/lang/String;)V");
        mSelectTrack_ = e->GetMethodID(c, "selectTrack", "(II)V");
        mPlay_ = e->GetMethodID(c, "play", "()V");
        mPause_ = e->GetMethodID(c, "pause", "()V");
        mStop_ = e->GetMethodID(c, "stop", "()V");
        mSeek_ = e->GetMethodID(c, "seek", "(D)V");
        mSetVolume_ = e->GetMethodID(c, "setVolume", "(I)V");
        mSetMute_ = e->GetMethodID(c, "setMute", "(Z)V");
        mPosition_ = e->GetMethodID(c, "position", "()D");
        mDuration_ = e->GetMethodID(c, "duration", "()D");
        mSetSpeed_ = e->GetMethodID(c, "setSpeed", "(D)V");
        mSetSubtitleScale_ = e->GetMethodID(c, "setSubtitleScale", "(D)V");
        e->DeleteLocalRef(c);
        ok_ = mLoad_ && mSelectTrack_ && mPlay_ && mPause_ && mStop_ && mSeek_ && mSetVolume_ && mSetMute_ && mPosition_ &&
              mDuration_ && mSetSpeed_ && mSetSubtitleScale_;
        clearException(e);
    }

    ~JniPlayer() override
    {
        if (JNIEnv* e = currentEnv()) e->DeleteGlobalRef(bridge_);
    }

    bool ok() const { return ok_; }

    // --- Avisos desde Kotlin (hilo principal) ---
    void notifyState(int s, const std::string& error)
    {
        if (s < 0 || s > static_cast<int>(vtv::PlayState::Error)) return;
        state_ = s;
        std::lock_guard<std::mutex> lock(mutex_);
        if (listener_) listener_->onPlayerStateChanged(static_cast<vtv::PlayState>(s), error);
    }

    /// Lista de pistas en JSON (desde Kotlin).
    void notifyTracks(const std::string& json)
    {
        std::vector<vtv::TrackInfo> list;
        vtv::JsonValue v;
        if (vtv::parseJson(json, v) && v.isArray()) {
            for (const auto& t : v.items) {
                vtv::TrackInfo ti;
                ti.type = t.str("type") == "audio" ? vtv::TrackInfo::Type::Audio : vtv::TrackInfo::Type::Subtitle;
                ti.id = static_cast<int>(t.num("id", 0));
                ti.lang = t.str("lang");
                ti.title = t.str("title");
                ti.codec = t.str("codec");
                ti.selected = t.flag("selected");
                ti.external = t.flag("external");
                list.push_back(std::move(ti));
            }
        }
        std::lock_guard<std::mutex> lock(mutex_);
        tracks_ = std::move(list);
        if (listener_) listener_->onPlayerTracksChanged();
    }

    void notifyVolume(int v, bool m)
    {
        volume_ = v;
        muted_ = m;
        std::lock_guard<std::mutex> lock(mutex_);
        if (listener_) listener_->onPlayerVolumeChanged(v, m);
    }

    // --- vtv::IPlayer ---
    void setListener(vtv::IPlayerListener* l) override
    {
        std::lock_guard<std::mutex> lock(mutex_);
        listener_ = l;
    }

    void load(const vtv::MediaInfo& m, bool autoplay) override
    {
        JNIEnv* e = currentEnv();
        if (!e || !ok_) return;
        jstring uri = toJString(e, m.uri);
        jstring title = toJString(e, m.title);
        jstring mime = toJString(e, m.mimeType);
        jclass strClass = e->FindClass("java/lang/String");
        jobjectArray subs = e->NewObjectArray(static_cast<jsize>(m.subtitles.size()), strClass, nullptr);
        for (size_t i = 0; i < m.subtitles.size(); ++i) {
            jstring sub = toJString(e, m.subtitles[i]);
            e->SetObjectArrayElement(subs, static_cast<jsize>(i), sub);
            e->DeleteLocalRef(sub);
        }
        {
            std::lock_guard<std::mutex> lock(mutex_);
            tracks_.clear();
        }
        e->CallVoidMethod(bridge_, mLoad_, uri, title, mime, static_cast<jint>(m.kind), static_cast<jboolean>(autoplay),
                          subs);
        clearException(e);
        e->DeleteLocalRef(subs);
        e->DeleteLocalRef(strClass);
        e->DeleteLocalRef(uri);
        e->DeleteLocalRef(title);
        e->DeleteLocalRef(mime);
    }

    void play() override { callVoid(mPlay_); }
    void pause() override { callVoid(mPause_); }
    void stop() override { callVoid(mStop_); }
    void seek(double s) override { callVoid(mSeek_, static_cast<jdouble>(s)); }
    void setVolume(int v) override { callVoid(mSetVolume_, static_cast<jint>(v)); }
    void setMute(bool m) override { callVoid(mSetMute_, static_cast<jboolean>(m)); }

    std::vector<vtv::TrackInfo> tracks() const override
    {
        std::lock_guard<std::mutex> lock(mutex_);
        return tracks_;
    }
    void selectTrack(vtv::TrackInfo::Type type, int id) override
    {
        callVoid(mSelectTrack_, static_cast<jint>(type), static_cast<jint>(id));
    }

    // ExoPlayer: velocidad y tamaño de subtítulos; el retraso de subtítulos no se admite.
    Capabilities capabilities() const override { return {true, true, false}; }
    void setSpeed(double s) override { callVoid(mSetSpeed_, static_cast<jdouble>(s)); }
    void setSubtitleScale(double s) override { callVoid(mSetSubtitleScale_, static_cast<jdouble>(s)); }

    double position() const override { return callDouble(mPosition_); }
    double duration() const override { return callDouble(mDuration_); }
    int volume() const override { return volume_; }
    bool muted() const override { return muted_; }
    vtv::PlayState state() const override { return static_cast<vtv::PlayState>(state_.load()); }

private:
    void callVoid(jmethodID m, ...)
    {
        JNIEnv* e = currentEnv();
        if (!e || !ok_) return;
        va_list args;
        va_start(args, m);
        e->CallVoidMethodV(bridge_, m, args);
        va_end(args);
        clearException(e);
    }

    double callDouble(jmethodID m) const
    {
        JNIEnv* e = currentEnv();
        if (!e || !ok_) return 0.0;
        const jdouble v = e->CallDoubleMethod(bridge_, m);
        clearException(e);
        return v;
    }

    jobject bridge_ = nullptr;
    jmethodID mLoad_ = nullptr, mSelectTrack_ = nullptr, mPlay_ = nullptr, mPause_ = nullptr, mStop_ = nullptr, mSeek_ = nullptr;
    jmethodID mSetVolume_ = nullptr, mSetMute_ = nullptr, mPosition_ = nullptr, mDuration_ = nullptr;
    jmethodID mSetSpeed_ = nullptr, mSetSubtitleScale_ = nullptr;
    bool ok_ = false;

    mutable std::mutex mutex_;
    vtv::IPlayerListener* listener_ = nullptr;
    std::vector<vtv::TrackInfo> tracks_;
    std::atomic<int> state_{static_cast<int>(vtv::PlayState::Idle)};
    std::atomic<int> volume_{100};
    std::atomic<bool> muted_{false};
};

// -----------------------------------------------------------------------------
// Estado global (una sola instancia del receptor)
// -----------------------------------------------------------------------------
std::mutex g_mutex;
std::unique_ptr<JniPlayer> g_player;
std::unique_ptr<vtv::Core> g_core;
int g_lastError = 0;

void stopLocked()
{
    if (g_core) g_core->stop();
    g_core.reset();
    g_player.reset();
}

} // namespace

// =============================================================================
// Funciones nativas de com.donatellatech.pintatvmobile.NativeCore
// =============================================================================
extern "C" {

JNIEXPORT jint JNICALL JNI_OnLoad(JavaVM* vm, void*)
{
    g_vm = vm;
    vtv::net::init();
#ifdef __ANDROID__
    vtv::log::setSink([](vtv::log::Level l, const std::string& tag, const std::string& msg) {
        const int prio = l == vtv::log::Level::Error  ? ANDROID_LOG_ERROR
                         : l == vtv::log::Level::Warn ? ANDROID_LOG_WARN
                         : l == vtv::log::Level::Info ? ANDROID_LOG_INFO
                                                      : ANDROID_LOG_DEBUG;
        __android_log_print(prio, "PintaTV", "%s: %s", tag.c_str(), msg.c_str());
    });
#endif
    return JNI_VERSION_1_6;
}

JNIEXPORT jboolean JNICALL Java_com_donatellatech_pintatvmobile_NativeCore_start(
    JNIEnv* env, jobject, jstring name, jstring uuid, jint port, jstring webRoot, jstring version, jobject bridge)
{
    std::lock_guard<std::mutex> lock(g_mutex);
    stopLocked();
    g_lastError = 0;

    g_player = std::make_unique<JniPlayer>(env, bridge);
    if (!g_player->ok()) {
        vtv::log::error("jni", "PlayerBridge no tiene los métodos esperados");
        g_player.reset();
        g_lastError = static_cast<int>(vtv::Core::Error::Network);
        return JNI_FALSE;
    }

    vtv::CoreConfig cfg;
    cfg.friendlyName = fromJString(env, name);
    cfg.uuid = fromJString(env, uuid);
    cfg.httpPort = static_cast<uint16_t>(port);
    cfg.webRoot = fromJString(env, webRoot);
    cfg.appName = "PintaTV";
    cfg.appVersion = fromJString(env, version);

    g_core = std::make_unique<vtv::Core>(*g_player);
    if (!g_core->start(cfg)) {
        g_lastError = static_cast<int>(g_core->lastError());
        stopLocked();
        return JNI_FALSE;
    }
    return JNI_TRUE;
}

JNIEXPORT void JNICALL Java_com_donatellatech_pintatvmobile_NativeCore_stop(JNIEnv*, jobject)
{
    std::lock_guard<std::mutex> lock(g_mutex);
    stopLocked();
}

JNIEXPORT jobjectArray JNICALL Java_com_donatellatech_pintatvmobile_NativeCore_remoteUrls(JNIEnv* env, jobject)
{
    std::vector<std::string> urls;
    {
        std::lock_guard<std::mutex> lock(g_mutex);
        if (g_core) urls = g_core->remoteUrls();
    }
    jclass strClass = env->FindClass("java/lang/String");
    jobjectArray arr = env->NewObjectArray(static_cast<jsize>(urls.size()), strClass, nullptr);
    for (size_t i = 0; i < urls.size(); ++i) {
        jstring s = toJString(env, urls[i]);
        env->SetObjectArrayElement(arr, static_cast<jsize>(i), s);
        env->DeleteLocalRef(s);
    }
    env->DeleteLocalRef(strClass);
    return arr;
}

JNIEXPORT jint JNICALL Java_com_donatellatech_pintatvmobile_NativeCore_lastError(JNIEnv*, jobject)
{
    std::lock_guard<std::mutex> lock(g_mutex);
    return g_lastError;
}

JNIEXPORT void JNICALL Java_com_donatellatech_pintatvmobile_NativeCore_onPlayerState(JNIEnv* env, jobject, jint state,
                                                                                  jstring error)
{
    const std::string err = fromJString(env, error);
    std::lock_guard<std::mutex> lock(g_mutex);
    if (g_player) g_player->notifyState(state, err);
}

JNIEXPORT void JNICALL Java_com_donatellatech_pintatvmobile_NativeCore_onPlayerVolume(JNIEnv*, jobject, jint volume,
                                                                                   jboolean muted)
{
    std::lock_guard<std::mutex> lock(g_mutex);
    if (g_player) g_player->notifyVolume(volume, muted == JNI_TRUE);
}

JNIEXPORT void JNICALL Java_com_donatellatech_pintatvmobile_NativeCore_onPlayerTracks(JNIEnv* env, jobject, jstring json)
{
    const std::string j = fromJString(env, json);
    std::lock_guard<std::mutex> lock(g_mutex);
    if (g_player) g_player->notifyTracks(j);
}

} // extern "C"
