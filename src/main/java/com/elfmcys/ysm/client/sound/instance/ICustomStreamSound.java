package com.elfmcys.ysm.client.sound.instance;

import net.minecraft.client.resources.sounds.Sound;
import net.minecraft.client.sounds.AudioStream;
import net.minecraft.client.sounds.SoundBufferLibrary;

import java.util.concurrent.CompletableFuture;

/**
 * In 26.1.2, SoundInstance no longer has getStream; SoundEngineMixin recognizes this interface and forwards it
 */
public interface ICustomStreamSound {
    CompletableFuture<AudioStream> getStream(SoundBufferLibrary soundBuffers, Sound sound, boolean looping);
}
