package com.example.eye_reminder_system;

import javax.sound.sampled.*;
import java.io.File;
import java.io.IOException;
import java.net.URL;

/**
 * Utility class for playing short audio clips.
 * Both overloads open the stream with try-with-resources so the
 * {@link AudioInputStream} is always closed after the clip is loaded,
 * regardless of whether playback succeeds.
 */
final class SoundPlayer {

    private SoundPlayer() {
    }

    /**
     * Plays the audio file at the given {@link URL}.
     * The clip is closed automatically when playback stops.
     */
    static void play(URL resource) throws UnsupportedAudioFileException, IOException, LineUnavailableException {
        try (AudioInputStream ais = AudioSystem.getAudioInputStream(resource)) {
            Clip clip = AudioSystem.getClip();
            clip.open(ais);
            clip.addLineListener(e -> {
                if (e.getType() == LineEvent.Type.STOP)
                    clip.close();
            });
            clip.start();
        }
    }

    /**
     * Plays the audio file at the given {@link File} path.
     * The clip is closed automatically when playback stops.
     */
    static void play(File file) throws UnsupportedAudioFileException, IOException, LineUnavailableException {
        try (AudioInputStream ais = AudioSystem.getAudioInputStream(file)) {
            Clip clip = AudioSystem.getClip();
            clip.open(ais);
            clip.addLineListener(e -> {
                if (e.getType() == LineEvent.Type.STOP)
                    clip.close();
            });
            clip.start();
        }
    }
}
