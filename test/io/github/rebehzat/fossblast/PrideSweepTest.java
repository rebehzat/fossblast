package io.github.rebehzat.fossblast;

public final class PrideSweepTest {
    private static void check(boolean pass) {
        if (!pass) throw new AssertionError();
    }

    private static void trajectory() {
        float stripe=PrideSweep.STRIPE, height=PrideSweep.HEIGHT;
        check(PrideSweep.DURATION==600);
        check(stripe>0 && height==8*stripe && height<=.4f);
        float speed=(1+height)/PrideSweep.DURATION;
        check(PrideSweep.top(0)+height<=0 && PrideSweep.top(PrideSweep.DURATION)>=1);
        // Every sampled height, including the first and last scanlines, must
        // see all six solid stripes exactly once, violet leading and red last.
        for (int row=0;row<=100;row++) {
            int previous=6, transitions=0;
            float lastTop=PrideSweep.top(0);
            for (int ms=1;ms<=PrideSweep.DURATION;ms++) {
                float top=PrideSweep.top(ms);
                check(top>lastTop && Math.abs(top-lastTop-speed)<.000001f);
                lastTop=top;
                float position=(row/100f-top)/stripe-1;
                if (position<0 || position>=6) continue;
                int color=(int)position;
                if (color!=previous) {
                    check(color==previous-1);
                    previous=color;
                    transitions++;
                }
            }
            check(transitions==6);
        }
    }

    public static void main(String[] args) {
        trajectory();
        PrideSweep sweep=new PrideSweep();
        check(sweep.elapsed(0)<0);
        check(!sweep.trigger(0,false,2,3,true));
        check(!sweep.trigger(0,true,2,3,false));
        check(!sweep.trigger(0,true,0,4,true));
        check(!sweep.trigger(0,true,1,2,true));
        check(sweep.trigger(0,true,1,3,true));
        // Repeated qualifying clears must not change the original timeline.
        for (int i=0;i<600;i++) {
            check(!sweep.trigger(i,true,2,4,true));
            check(sweep.elapsed(i)==i);
        }
        check(sweep.elapsed(600)<0);
        check(sweep.trigger(600,true,2,1,true));
        check(!sweep.trigger(1199,true,1,3,true));
        check(sweep.elapsed(1199)==599);
        // No automatic replay, even after a qualifying clear on the last tick.
        check(sweep.elapsed(1200)<0 && sweep.elapsed(1300)<0);
        check(!sweep.trigger(1300,true,1,2,true));
        check(sweep.trigger(1301,true,1,5,true));
        sweep.cancel();
        check(sweep.elapsed(1302)<0 && sweep.trigger(1302,true,2,1,true));
        check(!sweep.trigger(1303,true,2,3,false));
        check(sweep.elapsed(1304)<0);
        System.out.println("PrideSweepTest passed");
    }
}
