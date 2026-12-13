// JNI bridge for the WM Keyboard whole-word search. All entry points are
// serialized by GemmaEngine, including teardown and import validation.
#include <jni.h>
#include <memory>
#include <mutex>
#include "word_search.h"
#ifdef __ANDROID__
#include "mapped_file.h"
#endif

namespace {
struct Session {
    // Order matters: free the context and KV cache before unmapping weights.
    std::unique_ptr<llama_model, decltype(&llama_model_free)> model{nullptr, llama_model_free};
    std::unique_ptr<wm::WordSearch> words;
};

void init() {
    // No tokenizer, model or user input diagnostics in the system log.
    llama_log_set([](ggml_log_level, const char*, void*) {}, nullptr);
    llama_backend_init();
}

struct Path {
    JNIEnv* env;
    jstring path;
    const char* utf;
    ~Path() {
        if (utf) env->ReleaseStringUTFChars(path, utf);
    }
};
}

#define METHOD(name) Java_dev_patrickgold_florisboard_ime_nlp_wm_GemmaEngine_##name

extern "C" JNIEXPORT jlong JNICALL METHOD(open)(JNIEnv* env, jobject, jstring path) {
    try {
        static std::once_flag initialized;
        std::call_once(initialized, init);
        Path file{env, path, env->GetStringUTFChars(path, nullptr)};
        if (!file.utf) return 0;
        auto session = std::make_unique<Session>();
        auto params = llama_model_default_params();
        params.n_gpu_layers = 0;
        params.load_mode = LLAMA_LOAD_MODE_MMAP;
        session->model.reset(llama_model_load_from_file(file.utf, params));
        if (!session->model) return 0;
        session->words.reset(wm::WordSearch::open(session->model.get(), 2));
        if (!session->words) return 0;
#ifdef __ANDROID__
        // ggml repacks many of the weights. Discard duplicate read-only pages.
        wm::release_mapped_file(file.utf);
#endif
        return reinterpret_cast<jlong>(session.release());
    } catch (...) {
        return 0;
    }
}

extern "C" JNIEXPORT jbyteArray JNICALL METHOD(next)(
        JNIEnv* env, jobject, jlong handle, jbyteArray input, jdoubleArray probabilities) {
    try {
        auto* session = reinterpret_cast<Session*>(handle);
        if (!session) return nullptr;
        const jsize length = env->GetArrayLength(input);
        if (length <= 0 || length > 4096) return nullptr;
        std::string text(length, '\0');
        env->GetByteArrayRegion(input, 0, length, reinterpret_cast<jbyte*>(text.data()));
        if (env->ExceptionCheck()) return nullptr;
        const auto words = session->words->next(text, env->GetArrayLength(probabilities));
        if (words.empty()) return nullptr;
        std::string labels;
        std::vector<jdouble> scores;
        for (const auto& [word, score] : words) {
            if (!labels.empty()) labels += '\n';
            labels += word;
            scores.push_back(score);
        }
        env->SetDoubleArrayRegion(probabilities, 0, static_cast<jsize>(scores.size()), scores.data());
        if (env->ExceptionCheck()) return nullptr;
        const auto size = static_cast<jsize>(labels.size());
        auto result = env->NewByteArray(size);
        if (result) env->SetByteArrayRegion(result, 0, size, reinterpret_cast<const jbyte*>(labels.data()));
        return result;
    } catch (...) {
        return nullptr;
    }
}

extern "C" JNIEXPORT void JNICALL METHOD(reset)(JNIEnv*, jobject, jlong handle) {
    if (auto* session = reinterpret_cast<Session*>(handle)) session->words->reset();
}

extern "C" JNIEXPORT void JNICALL METHOD(close)(JNIEnv*, jobject, jlong handle) {
    delete reinterpret_cast<Session*>(handle);
}
