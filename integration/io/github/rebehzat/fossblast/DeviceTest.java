package io.github.rebehzat.fossblast;

import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.os.SystemClock;
import android.util.Log;
import android.view.MotionEvent;
import android.view.View;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

/** Runs in a separate test APK on a disposable Android emulator. Replaces app data. */
public final class DeviceTest extends Instrumentation {
    private GameActivity activity;
    private GameView view;
    private SharedPreferences prefs;
    private long down;

    @Override public void onCreate(Bundle args) { super.onCreate(args); start(); }

    private void check(boolean ok,String message) {
        if (!ok) throw new AssertionError(message);
    }

    private void ui(Runnable task) {
        AtomicReference<Throwable> error=new AtomicReference<>();
        runOnMainSync(()->{
            try { task.run(); } catch (Throwable t) { error.set(t); }
        });
        if (error.get()!=null) throw new AssertionError(error.get());
    }

    private void launch() {
        Intent start=new Intent(getTargetContext(),GameActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        activity=(GameActivity)startActivitySync(start);
        waitForIdleSync();
        view=activity.view;
        check(view.unit>0 && view.getChildCount()>0,"layout");
    }

    private void closeActivity() {
        ui(activity::finish);
        for (int i=0;i<600 && !activity.isDestroyed();i++) SystemClock.sleep(50);
        check(activity.isDestroyed(),"activity did not finish");
    }

    private View find(String prefix) {
        for (int i=0;i<view.getChildCount();i++) {
            View v=view.getChildAt(i);
            if (v.getContentDescription().toString().startsWith(prefix)) return v;
        }
        throw new AssertionError("Missing control "+prefix+" in "+view.page);
    }

    private void click(String prefix) {
        View v=find(prefix);
        check(v.isFocusable() && v.isClickable() && v.performClick(),"click "+prefix);
    }

    private void event(int action,float x,float y) {
        long now=SystemClock.uptimeMillis();
        if (action==MotionEvent.ACTION_DOWN) down=now;
        MotionEvent e=MotionEvent.obtain(down,now,action,view.left+x*view.unit,view.top+y*view.unit,0);
        view.dispatchTouchEvent(e);
        e.recycle();
    }

    private void tap(float x,float y) {
        event(MotionEvent.ACTION_DOWN,x,y);
        event(MotionEvent.ACTION_UP,x,y);
    }

    private void drag(int slot,int x,int y,int end) {
        Pieces.Shape s=view.game.piece(slot);
        float px=24+x*44+s.w*22, py=view.board+(y+s.h)*44+28;
        event(MotionEvent.ACTION_DOWN,76+slot*124,view.tray);
        event(MotionEvent.ACTION_MOVE,px,py);
        event(end,px,py);
    }

    private void secondFinger(float x,float y) {
        MotionEvent.PointerProperties a=new MotionEvent.PointerProperties();
        MotionEvent.PointerProperties b=new MotionEvent.PointerProperties();
        a.id=0;
        b.id=4;
        MotionEvent.PointerCoords c=new MotionEvent.PointerCoords();
        MotionEvent.PointerCoords d=new MotionEvent.PointerCoords();
        c.x=view.left+x*view.unit;
        c.y=view.top+y*view.unit;
        d.x=c.x+60;
        d.y=c.y+40;
        MotionEvent e=MotionEvent.obtain(down,SystemClock.uptimeMillis(),
            MotionEvent.ACTION_POINTER_DOWN | (1 << MotionEvent.ACTION_POINTER_INDEX_SHIFT),2,
            new MotionEvent.PointerProperties[]{a,b},new MotionEvent.PointerCoords[]{c,d},
            0,0,1,1,0,0,android.view.InputDevice.SOURCE_TOUCHSCREEN,0);
        view.dispatchTouchEvent(e);
        e.recycle();
    }

    private void interruptedStreams() {
        String old=view.game.save();
        float x=68,y=view.board+116;
        event(MotionEvent.ACTION_DOWN,76,view.tray);
        event(MotionEvent.ACTION_MOVE,x,y);
        view.onWindowFocusChanged(false);
        view.onWindowFocusChanged(true);
        event(MotionEvent.ACTION_UP,x,y);
        check(old.equals(view.game.save()),"focus loss committed a drag");
        event(MotionEvent.ACTION_DOWN,76,view.tray);
        event(MotionEvent.ACTION_MOVE,x,y);
        activity.onBackPressed();
        event(MotionEvent.ACTION_UP,x,y);
        check(view.page==GameView.Page.PLAY && old.equals(view.game.save()),"Back failed to cancel");
        event(MotionEvent.ACTION_DOWN,76,view.tray);
        event(MotionEvent.ACTION_MOVE,x,y);
        secondFinger(x,y);
        event(MotionEvent.ACTION_UP,x,y);
        check(old.equals(view.game.save()),"multi-touch committed a drag");
        event(MotionEvent.ACTION_DOWN,76,view.tray);
        long stale=down-1;
        MotionEvent e=MotionEvent.obtain(stale,SystemClock.uptimeMillis(),MotionEvent.ACTION_UP,
                view.left+x*view.unit,view.top+y*view.unit,0);
        view.dispatchTouchEvent(e);
        e.recycle();
        check(old.equals(view.game.save()),"stale release took a newer gesture");
        event(MotionEvent.ACTION_MOVE,x,y);
        // Android 9's shell swipe can supply a new down time on release.
        long release=Math.max(down+1,SystemClock.uptimeMillis());
        e=MotionEvent.obtain(release,release,MotionEvent.ACTION_UP,
                view.left+x*view.unit,view.top+y*view.unit,0);
        view.dispatchTouchEvent(e);
        e.recycle();
    }

    private void play() {
        check(view.page==GameView.Page.PLAY,"launch state");
        Game game=view.game;
        String old=game.save();
        drag(0,0,0,MotionEvent.ACTION_CANCEL);
        check(old.equals(game.save()),"cancel changed state");
        event(MotionEvent.ACTION_DOWN,76,view.tray);
        event(MotionEvent.ACTION_UP,399,view.tray-12);
        check(old.equals(game.save()),"drop outside");
        interruptedStreams();
        check(game.piece(0)==null && game.cells[0]==0 && game.cells[9]==4 && game.score==43
            && game.lines==2 && game.combo==1,"drag placement and cross clear");
        long oldScore=game.score;
        drag(1,1,1,MotionEvent.ACTION_UP);
        check(game.score==oldScore,"collision");
        tap(200,view.tray);
        find("Place with top left");
        tap(46+44*5,view.board+22);
        check(game.piece(1)==null && game.score>oldScore,"tap placement");
        tap(324,view.tray);
        click("Place with top left at row 6, column 1");
        check(game.dealt()==6 && game.piece(0)!=null,"deal");
        click("How to play");
        check(view.page==GameView.Page.HELP && game.paused,"help page");
        click("Got it");
        click("Pause and settings");
        click("Sound on");
        click("Haptics on");
        click("Calm effects off");
        check(view.calm,"calm effects enabled");
        click("How to play");
        check(view.back() && view.page==GameView.Page.PAUSE,"help back");
        click("Restart");
        click("Keep playing");
        check(game.score>0 && !game.paused,"restart canceled");
        event(MotionEvent.ACTION_DOWN,76,view.tray);
        view.suspend();
        check(game.paused && game.save().equals(prefs.getString("run",null)),"pause save");
    }

    private void hyperLines() {
        float previous=0;
        for (int i=0;i<=100;i++) {
            float strength=Studio.envelope(i/100f);
            check(strength>=0 && strength<=1 && (i<=18 ? strength>=previous : strength<=previous),
                    "single smooth bloom");
            previous=strength;
        }
        check(previous==0 && Studio.envelope(0)==0,"bloom boundaries");
        Game seed=new Game(0,true);
        while (seed.piece(0)!=Pieces.ALL[11]) seed=new Game(seed.seed+1,true);
        for (int j=2;j<8;j++) { seed.cells[j]=3; seed.cells[j*8]=5; }
        check(prefs.edit().clear().putBoolean("activeHyper",true)
                .putString("hyper.run",seed.save()).commit(),"Hyper fixture");
        launch();
        ui(()->{
            check(view.game.hyper,"launch Hyper");
            String old=view.game.save();
            drag(0,0,0,MotionEvent.ACTION_CANCEL);
            drag(0,2,0,MotionEvent.ACTION_UP);
            check(old.equals(view.game.save()),"Hyper cancel or rejected drop changed state");
            tap(76,view.tray);
            find("Place with top left at row 1, column 1. Clears 2 lines");
            tap(46,view.board+22);
            check(view.game.score==44 && view.game.lines==2 && view.game.cells[9]!=0,"Hyper cross");
            click("Pause and settings");
            click("Calm effects off");
            click("Music on");
            click("Haptics on");
            click("Resume");
            check(view.calm && !view.game.paused,"Hyper calm resume");
        });
        closeActivity();
        check(prefs.edit().putString("hyper.run",new Game(seed.seed,true).save()).commit(),"square fixture");
        launch();
        ui(()->{
            check(view.calm && !view.music && !view.beat.playing() && !view.game.haptics,
                    "Calm, music and haptics restored");
            drag(0,0,0,MotionEvent.ACTION_UP);
            Game g=view.game;
            check(g.score==4 && g.lines==0 && g.cells[0]!=0 && g.cells[1]!=0
                    && g.cells[8]!=0 && g.cells[9]!=0,"2 by 2 must stay");
        });
        closeActivity();
    }

    private void runCheck() throws Exception {
        prefs=getTargetContext().getSharedPreferences("local",Context.MODE_PRIVATE);
        Game fixture=new Game(42);
        // Seed 42 starts with a 2 by 2 corner. Its three squares complete a cross.
        for(int j=2;j<8;j++) { fixture.cells[j]=3; fixture.cells[j*8]=5; }
        fixture.cells[9]=4;
        check(prefs.edit().clear().putString("run",fixture.save()).commit(),"fixture");
        launch();
        ui(this::play);
        String saved=view.game.save();
        closeActivity();
        launch();
        ui(()->{
            check(view.page==GameView.Page.PAUSE && view.game.save().equals(saved),"restore after recreation");
            long record=view.game.best;
            click("Resume");
            check(!view.game.paused && !view.game.sound && !view.game.haptics && view.calm,"settings restored");
            String classic=view.game.save();
            click("Play Hyper");
            check(view.game.hyper && view.game.score==0 && view.game.best==0,"separate Hyper record");
            check(!view.game.sound && !view.game.haptics && view.calm,"shared preferences");
            drag(0,0,0,MotionEvent.ACTION_UP);
            check(view.game.best>0 && view.game.best<record,"Hyper placement");
            String hyper=view.game.save();
            click("Play Classic");
            check(view.game.save().equals(classic),"Classic preserved on mode switch");
            click("Play Hyper");
            check(view.game.save().equals(hyper),"Hyper preserved on mode switch");
            click("Pause and settings");
            click("Calm effects on");
            click("Play Classic");
            check(!view.calm && view.game.save().equals(classic),"switch from pause");
            click("Pause and settings");
            click("Restart");
            click("Start a new run");
            check(view.game.best==record && view.game.score==0 && view.game.dealt()==3,"confirmed restart");
        });
        closeActivity();
        Game last=new Game(0);
        while (last.piece(0).x.length!=1) last=new Game(last.seed+1);
        for (int i=0;i<64;i++) if ((i%8+i/8)%2==1) last.cells[i]=1;
        last.sound=false;
        last.haptics=false;
        check(prefs.edit().putString("run",last.save()).commit(),"terminal fixture");
        launch();
        CountDownLatch latch=new CountDownLatch(1);
        ui(()->{
            check(!view.game.over(),"one fit remains");
            drag(0,7,7,MotionEvent.ACTION_UP);
            check(view.game.over(),"missed final move");
            view.postDelayed(latch::countDown,900);
        });
        check(latch.await(30,TimeUnit.SECONDS),"end animation");
        ui(()->{
            check(view.page==GameView.Page.OVER,"missing end screen");
            click("Play Hyper");
            check(view.game.hyper,"switch from finished board");
            click("Play Classic");
            check(view.page==GameView.Page.OVER,"return to finished board");
            click("Play again");
            check(!view.game.over() && view.game.score==0 && view.page==GameView.Page.PLAY,"play again");
        });
        closeActivity();
        hyperLines();
        prefs.edit().clear().commit();
    }

    static void requireEmulator() {
        String hardware=android.os.Build.HARDWARE;
        if (!hardware.startsWith("ranchu") && !hardware.startsWith("goldfish"))
            throw new IllegalStateException("Tests require a disposable Android emulator");
    }

    @Override public void onStart() {
        Bundle result=new Bundle();
        try {
            requireEmulator();
            runCheck();
            result.putString("stream","FOSSBlast DEVICE PASS. Touch, cancellation, cross clear, tap, deal, menus, restore, restart, game over.");
            finish(-1,result);
        } catch (Throwable t) {
            result.putString("stream","DEVICE FAIL\n"+Log.getStackTraceString(t));
            finish(0,result);
        }
    }
}
