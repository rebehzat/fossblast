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
        Game game = Game.restore(prefs.getString("run", null));
        if (game == null) {
            game = new Game(newSeed());
            game.best = Math.max(0, prefs.getLong("record",0));
        }
        sounds = new Chimes(this);
        view = new GameView(this, game, sounds);
        setContentView(view);
        persist(game);
    }

    long newSeed() { return new java.util.Random().nextLong(); }

    void persist(Game game) {
        prefs.edit().putString("run", game.save()).putLong("record", game.best).apply();
    }

    @Override protected void onPause() {
        view.suspend();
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
