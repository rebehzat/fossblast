package io.github.rebehzat.fossblast;

public final class PrideSweepTest {
    private static void check(boolean pass) {
        if (!pass) throw new AssertionError();
    }

    private static void trajectory() {
        float stripe=PrideSweep.STRIPE, height=PrideSweep.HEIGHT;
        check(PrideSweep.DURATION>=1250 && PrideSweep.DURATION<=1400);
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
        check(PrideSweep.COOLDOWN>=5200);
        for (int i=0;i<PrideSweep.COOLDOWN;i++) {
            check(!sweep.trigger(i,true,2,4,true));
            check(sweep.elapsed(i)==(i<PrideSweep.DURATION ? i : -1));
        }
        int next=PrideSweep.COOLDOWN;
        check(sweep.trigger(next,true,2,1,true));
        sweep.cancel();
        check(sweep.elapsed(next+10)<0 && !sweep.trigger(next+11,true,2,1,true));
        check(sweep.trigger(next*2,true,1,5,true));
        check(!sweep.trigger(next*2+1,true,2,3,false));
        check(sweep.elapsed(next*2+2)<0);
        System.out.println("PrideSweepTest passed");
    }
}
