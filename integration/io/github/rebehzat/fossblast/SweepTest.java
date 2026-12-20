package io.github.rebehzat.fossblast;

import android.animation.ValueAnimator;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.view.MotionEvent;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;

/** Trigger through Activity input. Sample the Android renderer at fixed times
 * so even a software emulator can inspect the complete animation. */
final class SweepTest {
    private final HomeTest test;
    private final SharedPreferences prefs;
    private final File folder;

    SweepTest(HomeTest test) {
        this.test=test;
        Context target=test.getTargetContext();
        prefs=target.getSharedPreferences("local",Context.MODE_PRIVATE);
        folder=new File(target.getExternalFilesDir(null),"sweep");
        test.check(folder.isDirectory() || folder.mkdirs(),"frame directory");
    }

    private String fixture(boolean hyper) {
        Game game=new Game(37,hyper);
        test.check(game.piece(0)==Pieces.ALL[0],"need a single tile");
        for (int i=0;i<8;i++) if (i!=3) {
            game.cells[24+i]=1+i%7;
            game.cells[3+8*i]=7-i%7;
        }
        game.cells[9]=game.cells[10]=game.cells[17]=1;
        game.cells[45]=game.cells[46]=game.cells[53]=game.cells[54]=4;
        return game.save();
    }

    private void clear(boolean hyper,boolean calm,boolean expected) {
        test.ui(()->{
            GameView v=test.view;
            if (v.game.hyper!=hyper) v.getChildAt(0).performClick();
            test.check(v.game.hyper==hyper && v.game.lines==0,"mode and fixture");
            v.calm=calm;
            test.touch(MotionEvent.ACTION_DOWN,76,v.tray);
            test.touch(MotionEvent.ACTION_UP,76,v.tray);
            test.touch(MotionEvent.ACTION_DOWN,178,v.board+154);
            test.touch(MotionEvent.ACTION_UP,178,v.board+154);
            test.check(v.game.lines==2 && v.game.score==41,"cross clear");
            test.check((v.sweep.elapsed(v.movedAt)>=0)==expected,"trigger");
        });
    }

    private Bitmap frame(String name,int age) throws IOException {
        GameView v=test.view;
        Bitmap image=Bitmap.createBitmap(v.getWidth()/2,v.getHeight()/2,Bitmap.Config.ARGB_8888);
        test.ui(()->{
            Canvas c=new Canvas(image);
            c.scale(.5f,.5f);
            v.drawScene(c,v.movedAt+age);
        });
        if (name!=null) {
            try (FileOutputStream stream=new FileOutputStream(new File(folder,name+".png"))) {
                test.check(image.compress(Bitmap.CompressFormat.PNG,100,stream),"write "+name);
            }
        }
        return image;
    }

    private void suppressed(String name) throws IOException {
        Bitmap actual=frame(name,PrideSweep.PEAK);
        test.ui(test.view.sweep::cancel);
        test.check(actual.sameAs(frame(null,PrideSweep.PEAK)),name+" changed the frame");
    }

    // Compare with an identical render at the same clock time, minus the sweep.
    // Allow foreground objects, e.g. opaque gems, to occlude some samples.
    private void colors(Bitmap peak,Bitmap reference) {
        int[] flag={0xff2420,0xff8610,0xffe829,0x14c45c,0x1865ff,0xad39ee};
        int w=peak.getWidth(),h=peak.getHeight();
        for (int band=0;band<6;band++) {
            int matches=0,total=0;
            for (int y=band*h/6+1;y<(band+1)*h/6;y+=5) for (int x=1;x<w;x+=5) {
                int a=peak.getPixel(x,y), b=reference.getPixel(x,y);
                if (a!=b && (tinted(a,b,flag[band],48) || tinted(a,b,flag[band],87))) matches++;
                total++;
            }
            test.check(matches>total/3,"wrong or faint stripe "+band);
        }
    }

    private boolean tinted(int a,int b,int color,int opacity) {
        for (int shift=0;shift<=16;shift+=8) {
            int base=(b>>shift)&255, tint=(color>>shift)&255;
            int expected=base+(tint-base)*opacity/255;
            if (Math.abs(((a>>shift)&255)-expected)>4) return false;
        }
        return true;
    }

    void run(boolean reduced) throws IOException {
        test.check(prefs.edit().clear().putBoolean("activeHyper",reduced)
                .putBoolean("music",false).putBoolean("sound",false).putBoolean("haptics",false)
                .putString("run",fixture(false)).putString("hyper.run",fixture(true)).commit(),"seed");
        test.launch();
        test.check(ValueAnimator.areAnimatorsEnabled()!=reduced,"Android animation setting");
        if (reduced) {
            clear(true,false,false);
            suppressed("reduced");
        } else {
            // Exercise the exclusions before a sweep can start a cooldown.
            clear(false,false,false);
            suppressed("classic");
            clear(true,true,false);
            suppressed("calm");
            test.ui(()->test.view.getChildAt(0).performClick());
            test.check(prefs.edit().putString("hyper.run",fixture(true)).commit(),"reset fixture");
            clear(true,false,true);
            frame("enter",190);
            Bitmap peak=frame("peak",PrideSweep.PEAK);
            frame("fade",600);
            frame("end",PrideSweep.DURATION);
            test.ui(test.view.sweep::cancel);
            colors(peak,frame("reference",PrideSweep.PEAK));
            test.ui(()->{
                GameView v=test.view;
                long next=v.movedAt+PrideSweep.COOLDOWN;
                test.check(v.sweep.trigger(next,true,1,3,true),"combo");
                v.suspend();
                test.check(v.sweep.elapsed(next+1)<0,"pause cancellation");
            });
        }
        test.ui(test.activity::finish);
    }
}
