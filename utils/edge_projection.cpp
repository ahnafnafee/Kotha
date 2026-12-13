// Optional ARM64 projection for devices exposing the Google Edge TPU via NNAPI.
#include <android/NeuralNetworks.h>
#include <jni.h>
#include <cstring>
#include <memory>
#include <vector>

namespace {
constexpr int width = 256;
constexpr int outputs = 32768;
constexpr float scale = 1.f / 512;
using Model = std::unique_ptr<ANeuralNetworksModel, decltype(&ANeuralNetworksModel_free)>;
using Compilation = std::unique_ptr<ANeuralNetworksCompilation, decltype(&ANeuralNetworksCompilation_free)>;
using Execution = std::unique_ptr<ANeuralNetworksExecution, decltype(&ANeuralNetworksExecution_free)>;

// The Kotlin singleton serializes calls. Retain constants for the lifetime of the model.
struct Projection {
    std::vector<uint8_t> weights;
    std::vector<int32_t> bias;
    Model model{nullptr, ANeuralNetworksModel_free};
    Compilation compiled{nullptr, ANeuralNetworksCompilation_free};
};
std::unique_ptr<Projection> active;

const ANeuralNetworksDevice* accelerator() {
    uint32_t count = 0;
    if (ANeuralNetworks_getDeviceCount(&count)) return nullptr;
    for (uint32_t i = 0; i < count; ++i) {
        ANeuralNetworksDevice* device = nullptr;
        const char* name = nullptr;
        if (!ANeuralNetworks_getDevice(i, &device) && !ANeuralNetworksDevice_getName(device, &name)
            && name && !strcmp(name, "google-edgetpu")) return device;
    }
    return nullptr;
}
}

#define JNI_METHOD(name) Java_dev_patrickgold_florisboard_ime_nlp_latin_EdgeProjection_##name
extern "C" JNIEXPORT jboolean JNICALL JNI_METHOD(available)(JNIEnv*, jobject) {
    return accelerator() != nullptr;
}

extern "C" JNIEXPORT jboolean JNICALL JNI_METHOD(prepare)(JNIEnv* env, jobject, jbyteArray bytes) {
    const auto* device = accelerator();
    if (!device || env->GetArrayLength(bytes) != width * outputs) return false;
    auto p = std::make_unique<Projection>();
    p->weights.resize(width * outputs);
    p->bias.resize(outputs);
    env->GetByteArrayRegion(bytes, 0, width * outputs, reinterpret_cast<jbyte*>(p->weights.data()));
    ANeuralNetworksModel* m = nullptr;
    if (ANeuralNetworksModel_create(&m)) return false;
    p->model.reset(m);
    uint32_t input[] = {1, width}, weights[] = {outputs, width}, bias[] = {outputs}, output[] = {1, outputs};
    ANeuralNetworksOperandType types[] = {
        {ANEURALNETWORKS_TENSOR_QUANT8_ASYMM, 2, input, scale, 128},
        {ANEURALNETWORKS_TENSOR_QUANT8_ASYMM, 2, weights, scale, 128},
        {ANEURALNETWORKS_TENSOR_INT32, 1, bias, scale * scale, 0},
        {ANEURALNETWORKS_INT32, 0, nullptr, 0, 0},
        {ANEURALNETWORKS_TENSOR_QUANT8_ASYMM, 2, output, 1.f / 256, 64},
    };
    for (auto& type : types) if (ANeuralNetworksModel_addOperand(m, &type)) return false;
    int32_t activation = ANEURALNETWORKS_FUSED_NONE;
    uint32_t inputs[] = {0, 1, 2, 3}, result[] = {4};
    bool supported = false;
    if (ANeuralNetworksModel_setOperandValue(m, 1, p->weights.data(), p->weights.size()) ||
        ANeuralNetworksModel_setOperandValue(m, 2, p->bias.data(), outputs * sizeof(int32_t)) ||
        ANeuralNetworksModel_setOperandValue(m, 3, &activation, sizeof(activation)) ||
        ANeuralNetworksModel_addOperation(m, ANEURALNETWORKS_FULLY_CONNECTED, 4, inputs, 1, result) ||
        ANeuralNetworksModel_identifyInputsAndOutputs(m, 1, inputs, 1, result) ||
        ANeuralNetworksModel_finish(m) ||
        ANeuralNetworksModel_getSupportedOperationsForDevices(m, &device, 1, &supported) || !supported)
        return false;
    ANeuralNetworksCompilation* c = nullptr;
    if (ANeuralNetworksCompilation_createForDevices(m, &device, 1, &c)) return false;
    p->compiled.reset(c);
    if (ANeuralNetworksCompilation_finish(c)) return false;
    active = std::move(p);
    return true;
}

extern "C" JNIEXPORT jbyteArray JNICALL JNI_METHOD(score)(JNIEnv* env, jobject, jbyteArray features) {
    if (!active || env->GetArrayLength(features) != width) return nullptr;
    jbyte x[width];
    std::vector<jbyte> y(outputs);
    env->GetByteArrayRegion(features, 0, width, x);
    ANeuralNetworksExecution* e = nullptr;
    if (ANeuralNetworksExecution_create(active->compiled.get(), &e)) return nullptr;
    Execution execution(e, ANeuralNetworksExecution_free);
    if (ANeuralNetworksExecution_setInput(e, 0, nullptr, x, width) ||
        ANeuralNetworksExecution_setOutput(e, 0, nullptr, y.data(), outputs) ||
        ANeuralNetworksExecution_compute(e)) return nullptr;
    auto result = env->NewByteArray(outputs);
    if (result) env->SetByteArrayRegion(result, 0, outputs, y.data());
    return result;
}
