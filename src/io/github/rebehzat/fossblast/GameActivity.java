package io.github.rebehzat.fossblast;

import android.app.Activity;
import android.content.SharedPreferences;
import android.os.Build;
import android.os.Bundle;
import android.view.View;
import android.view.Window;

public final class GameActivity extends Activity {
    GameView view;
    private SharedPreferences prefs;
    private Chimes sounds;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        Window window = getWindow();
        if (Build.VERSION.SDK_INT >= 30) window.setDecorFitsSystemWindows(false);
        else window.getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LAYOUT_STABLE |
            View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
        prefs = getSharedPreferences("local", MODE_PRIVATE);
        Game game = load(prefs.getBoolean("activeHyper",false));
        sounds = new Chimes(this);
        view = new GameView(this, game, sounds);
        setContentView(view);
        persist(game);
    }

    long newSeed() { return new java.util.Random().nextLong(); }

    Game load(boolean hyper) {
        String prefix=hyper ? "hyper." : "";
        Game game=Game.restore(prefs.getString(prefix+"run",null));
        if (game==null || game.hyper!=hyper) game=new Game(newSeed(),hyper);
        game.best=Math.max(game.best,prefs.getLong(prefix+"record",0));
        // On first launch after upgrading, inherit the 1.0 preferences from its save.
        game.sound=prefs.getBoolean("sound",game.sound);
        game.haptics=prefs.getBoolean("haptics",game.haptics);
        return game;
    }

    boolean music() { return prefs.getBoolean("music",true); }
    boolean cues() { return prefs.getBoolean("hyperCues",true); }
    boolean calm() { return prefs.getBoolean("calm",false); }

    void persist(Game game) {
        String prefix=game.hyper ? "hyper." : "";
        prefs.edit().putString(prefix+"run",game.save()).putLong(prefix+"record",game.best)
            .putBoolean("activeHyper",game.hyper).putBoolean("sound",game.sound)
            .putBoolean("music",view.music).putBoolean("hyperCues",view.cues)
            .putBoolean("haptics",game.haptics).putBoolean("calm",view.calm).apply();
    }

    @Override protected void onResume() {
        super.onResume();
        view.foreground=true;
        view.syncAudio();
    }

    @Override protected void onPause() {
        // A task switch interrupts input. Only an explicit user pause opens the pause menu.
        view.backgrounded();
        sounds.hush();
        super.onPause();
    }

    @Override protected void onDestroy() {
        view.shutdown();
        sounds.close();
        super.onDestroy();
    }

    @Override public void onBackPressed() {
        if (!view.back()) super.onBackPressed();
    }
}
