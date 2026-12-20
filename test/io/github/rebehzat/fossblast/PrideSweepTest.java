package io.github.rebehzat.fossblast;

public final class PrideSweepTest {
    private static void check(boolean pass) {
        if (!pass) throw new AssertionError();
    }

    public static void main(String[] args) {
        PrideSweep sweep=new PrideSweep();
        check(sweep.elapsed(0)<0);
        check(!sweep.trigger(0,false,2,3,true));
        check(!sweep.trigger(0,true,2,3,false));
        check(!sweep.trigger(0,true,0,4,true));
        check(!sweep.trigger(0,true,1,2,true));
        check(sweep.trigger(0,true,1,3,true));
        check(PrideSweep.DURATION>=550 && PrideSweep.DURATION<=850);
        check(PrideSweep.COOLDOWN>PrideSweep.DURATION);
        float previous=0, edge=0;
        for (int i=0;i<PrideSweep.COOLDOWN;i++) {
            check(!sweep.trigger(i,true,2,4,true));
            check(sweep.elapsed(i)==(i<PrideSweep.DURATION ? i : -1));
            float level=PrideSweep.strength(i), front=PrideSweep.front(i);
            check(level>=0 && level<=1 && Math.abs(level-previous)<.005f);
            check(i<=PrideSweep.PEAK ? level>=previous : level<=previous);
            check(front>=edge && front-edge<.005f);
            if (i>=PrideSweep.PEAK) check(front==1+PrideSweep.FEATHER);
            if (i==0 || i>=PrideSweep.DURATION) check(level==0);
            if (i==PrideSweep.PEAK) check(level==1);
            previous=level;
            edge=front;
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
