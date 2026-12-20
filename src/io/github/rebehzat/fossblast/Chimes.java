package io.github.rebehzat.fossblast;

import android.content.Context;
import android.media.AudioAttributes;
import android.media.SoundPool;

final class Chimes {
    static final int PLUCK = 0, SWEEP = 1, BLOOM = 2, REST = 3, PRISM = 4;
    private final SoundPool pool;
    private final int[] ids = new int[5];
    private final boolean[] ready = new boolean[5];

    Chimes(Context context) {
        AudioAttributes attrs = new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build();
        pool = new SoundPool.Builder().setAudioAttributes(attrs).setMaxStreams(5).build();
        pool.setOnLoadCompleteListener((p, id, status) -> {
            for (int i = 0; i < ids.length; ++i) if (ids[i] == id) ready[i] = status == 0;
        });
        int[] sounds = {R.raw.pluck, R.raw.sweep, R.raw.bloom, R.raw.rest, R.raw.prism};
        for (int i = 0; i < ids.length; i++) ids[i] = pool.load(context, sounds[i], 1);
    }

    void play(int index, int combo) {
        float rate = 1f + Math.min(Math.max(0, combo - 1), 5) * 0.047f;
        if (ready[index]) pool.play(ids[index], .46f, .46f, 1, 0, rate);
    }

    void hush() { pool.autoPause(); }
    void close() { pool.release(); }
}
