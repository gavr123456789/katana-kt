#include "katana_ogg_decoder.h"
#include "stb_vorbis.c"

#include <stdint.h>
#include <stdio.h>
#include <stdlib.h>

#define MAX_PCM_BYTES (128u * 1024u * 1024u)

static int write_u16(FILE *file, uint16_t value) {
    const unsigned char bytes[] = {
        (unsigned char)(value & 0xff),
        (unsigned char)((value >> 8) & 0xff)
    };
    return fwrite(bytes, 1, sizeof(bytes), file) == sizeof(bytes);
}

static int write_u32(FILE *file, uint32_t value) {
    const unsigned char bytes[] = {
        (unsigned char)(value & 0xff),
        (unsigned char)((value >> 8) & 0xff),
        (unsigned char)((value >> 16) & 0xff),
        (unsigned char)((value >> 24) & 0xff)
    };
    return fwrite(bytes, 1, sizeof(bytes), file) == sizeof(bytes);
}

int katana_decode_ogg_to_wav(const char *input_path, const char *output_path) {
    int open_error = 0;
    stb_vorbis *stream = stb_vorbis_open_filename(input_path, &open_error, NULL);
    if (stream == NULL) return -1;

    const stb_vorbis_info info = stb_vorbis_get_info(stream);
    const unsigned int frame_count = stb_vorbis_stream_length_in_samples(stream);
    stb_vorbis_close(stream);

    if (frame_count == 0 || info.channels < 1 || info.channels > 2 || info.sample_rate == 0) {
        return -1;
    }
    const uint64_t estimated_pcm_bytes =
        (uint64_t)frame_count * (uint64_t)info.channels * sizeof(int16_t);
    if (estimated_pcm_bytes > MAX_PCM_BYTES || estimated_pcm_bytes > UINT32_MAX - 36u) {
        return -2;
    }

    int channels = 0;
    int sample_rate = 0;
    short *samples = NULL;
    const int decoded_frames = stb_vorbis_decode_filename(input_path, &channels, &sample_rate, &samples);
    if (decoded_frames <= 0 || samples == NULL) {
        free(samples);
        return -1;
    }

    const uint64_t pcm_bytes =
        (uint64_t)decoded_frames * (uint64_t)channels * sizeof(*samples);
    if (channels != info.channels || sample_rate != (int)info.sample_rate ||
        pcm_bytes > MAX_PCM_BYTES || pcm_bytes > UINT32_MAX - 36u) {
        free(samples);
        return -2;
    }

    FILE *output = fopen(output_path, "wb");
    if (output == NULL) {
        free(samples);
        return -3;
    }

    const uint32_t byte_rate = (uint32_t)sample_rate * (uint32_t)channels * 2u;
    const uint16_t block_align = (uint16_t)(channels * 2);
    int succeeded =
        fwrite("RIFF", 1, 4, output) == 4 &&
        write_u32(output, 36u + (uint32_t)pcm_bytes) &&
        fwrite("WAVEfmt ", 1, 8, output) == 8 &&
        write_u32(output, 16u) &&
        write_u16(output, 1u) &&
        write_u16(output, (uint16_t)channels) &&
        write_u32(output, (uint32_t)sample_rate) &&
        write_u32(output, byte_rate) &&
        write_u16(output, block_align) &&
        write_u16(output, 16u) &&
        fwrite("data", 1, 4, output) == 4 &&
        write_u32(output, (uint32_t)pcm_bytes) &&
        fwrite(samples, 1, (size_t)pcm_bytes, output) == (size_t)pcm_bytes;

    if (fclose(output) != 0) succeeded = 0;
    free(samples);
    if (!succeeded) {
        remove(output_path);
        return -3;
    }
    return 0;
}
