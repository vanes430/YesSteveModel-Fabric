# Audio fixtures

`manifest.json` records 14 synthetic Vorbis/Opus inputs, their encoded SHA-256 hashes, and independently decoded frame counts. Java tests only use the encoded files; PCM hashes record the generator's FFmpeg reference decode results.

Run `python docs/tools/generate_audio_fixtures.py --ffmpeg <ffmpeg> --ffprobe <ffprobe>` from the project root to regenerate. FFmpeg is not required to run the tests. `YSM_AUDIO_FIXTURE_DIR` can override the default fixture directory.
