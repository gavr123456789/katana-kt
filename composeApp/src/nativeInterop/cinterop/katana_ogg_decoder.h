#ifndef KATANA_OGG_DECODER_H
#define KATANA_OGG_DECODER_H

/* Decode Ogg Vorbis to a temporary 16-bit PCM WAV file. Returns zero on success. */
int katana_decode_ogg_to_wav(const char *input_path, const char *output_path);

#endif
