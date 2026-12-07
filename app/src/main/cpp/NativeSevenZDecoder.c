#include <jni.h>
#include <lzma.h>
#include <stddef.h>
#include <stdint.h>
#include <stdlib.h>

#define BUFFER (64 * 1024)
#define FIELD 17
#define MAX_BUDGET (320L << 20)

typedef union { size_t bytes; max_align_t alignment; } Block;
typedef struct {
    lzma_stream stream;
    lzma_allocator allocator;
    size_t cap, used, peak;
    uint8_t input[BUFFER], output[BUFFER];
} Decoder;

static void *reserve(void *opaque, size_t count, size_t size) {
    Decoder *decoder = opaque;
    if (size == 0 || count > (SIZE_MAX - sizeof(Block)) / size) return NULL;
    size_t bytes = count * size + sizeof(Block);
    if (bytes > decoder->cap - decoder->used) return NULL;
    Block *block = malloc(bytes);
    if (block == NULL) return NULL;
    block->bytes = bytes;
    decoder->used += bytes;
    if (decoder->used > decoder->peak) decoder->peak = decoder->used;
    return block + 1;
}

static void unreserve(void *opaque, void *allocation) {
    if (allocation == NULL) return;
    Decoder *decoder = opaque;
    Block *block = (Block *)allocation - 1;
    decoder->used -= block->bytes;
    free(block);
}

static uint64_t required(jint dictionary) {
    if (dictionary <= 0 || dictionary > (256 << 20)) return UINT64_MAX;
    lzma_options_lzma options = { .dict_size = (uint32_t)dictionary };
    lzma_filter filters[] = {{ LZMA_FILTER_LZMA2, &options }, { LZMA_VLI_UNKNOWN, NULL }};
    uint64_t result = lzma_raw_decoder_memusage(filters);
    return result > UINT64_MAX - sizeof(Decoder) ? UINT64_MAX : result + sizeof(Decoder);
}

JNIEXPORT jlong JNICALL Java_me_magnum_melonds_common_romprocessors_NativeSevenZDecoder_estimate(JNIEnv *env, jclass type, jint dictionary) {
    (void)env; (void)type;
    uint64_t result = required(dictionary);
    return result > INT64_MAX ? -1 : (jlong)result;
}

JNIEXPORT jlong JNICALL Java_me_magnum_melonds_common_romprocessors_NativeSevenZDecoder_allocate(JNIEnv *env, jclass type, jint dictionary, jlong cap) {
    (void)env; (void)type;
    if (cap <= 0 || cap > MAX_BUDGET || required(dictionary) > (uint64_t)cap) return 0;
    Decoder *decoder = calloc(1, sizeof(*decoder));
    if (decoder == NULL) return 0;
    decoder->cap = (size_t)cap - sizeof(*decoder);
    decoder->stream = (lzma_stream)LZMA_STREAM_INIT;
    decoder->allocator = (lzma_allocator){ reserve, unreserve, decoder };
    decoder->stream.allocator = &decoder->allocator;
    lzma_options_lzma options = { .dict_size = (uint32_t)dictionary };
    lzma_filter filters[] = {{ LZMA_FILTER_LZMA2, &options }, { LZMA_VLI_UNKNOWN, NULL }};
    if (lzma_raw_decoder(&decoder->stream, filters) != LZMA_OK) {
        lzma_end(&decoder->stream);
        free(decoder);
        return 0;
    }
    return (jlong)(uintptr_t)decoder;
}

JNIEXPORT jlong JNICALL Java_me_magnum_melonds_common_romprocessors_NativeSevenZDecoder_used(JNIEnv *env, jclass type, jlong handle) {
    (void)env; (void)type;
    const Decoder *decoder = (const Decoder *)(uintptr_t)handle;
    return (jlong)(decoder->peak + sizeof(*decoder));
}

JNIEXPORT jlong JNICALL Java_me_magnum_melonds_common_romprocessors_NativeSevenZDecoder_step(JNIEnv *env, jclass type, jlong handle,
        jbyteArray input, jint in_off, jint in_count, jbyteArray output, jint out_off, jint out_count, jboolean finish) {
    (void)type;
    const jlong error = (jlong)LZMA_PROG_ERROR << (2 * FIELD);
    if (handle == 0 || input == NULL || output == NULL || in_off < 0 || in_count < 0 || in_count > BUFFER
            || out_off < 0 || out_count < 1 || out_count > BUFFER
            || in_off > (*env)->GetArrayLength(env, input) - in_count
            || out_off > (*env)->GetArrayLength(env, output) - out_count) return error;
    Decoder *decoder = (Decoder *)(uintptr_t)handle;
    if (in_count != 0) {
        (*env)->GetByteArrayRegion(env, input, in_off, in_count, (jbyte *)decoder->input);
        if ((*env)->ExceptionCheck(env)) return error;
    }
    decoder->stream.next_in = decoder->input;
    decoder->stream.avail_in = (size_t)in_count;
    decoder->stream.next_out = decoder->output;
    decoder->stream.avail_out = (size_t)out_count;
    lzma_ret status = lzma_code(&decoder->stream, finish ? LZMA_FINISH : LZMA_RUN);
    size_t consumed = (size_t)in_count - decoder->stream.avail_in;
    size_t produced = (size_t)out_count - decoder->stream.avail_out;
    if ((status == LZMA_OK || status == LZMA_STREAM_END) && produced != 0) {
        (*env)->SetByteArrayRegion(env, output, out_off, (jsize)produced, (jbyte *)decoder->output);
        if ((*env)->ExceptionCheck(env)) return error;
    }
    return ((jlong)status << (2 * FIELD)) | ((jlong)consumed << FIELD) | (jlong)produced;
}

JNIEXPORT void JNICALL Java_me_magnum_melonds_common_romprocessors_NativeSevenZDecoder_release(JNIEnv *env, jclass type, jlong handle) {
    (void)env; (void)type;
    Decoder *decoder = (Decoder *)(uintptr_t)handle;
    if (decoder != NULL) {
        lzma_end(&decoder->stream);
        free(decoder);
    }
}
