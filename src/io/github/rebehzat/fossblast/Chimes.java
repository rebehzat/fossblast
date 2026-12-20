package io.github.rebehzat.fossblast;

import android.content.Context;
import android.media.AudioAttributes;
import android.media.SoundPool;

final class Chimes {
    static final int PLUCK = 0, SWEEP = 1, BLOOM = 2, REST = 3, DROP = 4, CHORD = 5, CASCADE = 9;
    private static final int[] SOUNDS = {
        R.raw.pluck, R.raw.sweep, R.raw.bloom, R.raw.rest, R.raw.drop,
        R.raw.chord0, R.raw.chord1, R.raw.chord2, R.raw.chord3,
        R.raw.cascade0, R.raw.cascade1, R.raw.cascade2, R.raw.cascade3
    };
    private final SoundPool pool;
    private final int[] ids = new int[SOUNDS.length];
    private final boolean[] ready = new boolean[SOUNDS.length];

    Chimes(Context context) {
        AudioAttributes attrs = new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build();
        pool = new SoundPool.Builder().setAudioAttributes(attrs).setMaxStreams(5).build();
        pool.setOnLoadCompleteListener((p, id, status) -> {
            for (int i = 0; i < ids.length; ++i) if (ids[i] == id) ready[i] = status == 0;
        });
        for (int i = 0; i < ids.length; i++) ids[i] = pool.load(context, SOUNDS[i], 1);
    }

    void play(int index, int combo) {
        float rate = 1f + Math.min(Math.max(0, combo - 1), 5) * 0.047f;
        if (ready[index]) pool.play(ids[index], .46f, .46f, 1, 0, rate);
    }

    void hyper(int lines,int combo) {
        int step=Math.max(0,combo-1)%4;
        int cue=lines==0 ? DROP : (lines>1 ? CASCADE : CHORD)+step;
        // The chord voicings carry the progression at their recorded pitch.
        play(cue,0);
    }

    void hush() { pool.autoPause(); }
    void close() { pool.release(); }
}
