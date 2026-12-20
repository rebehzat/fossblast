package io.github.rebehzat.fossblast;

import java.util.Arrays;
import java.util.Random;

public final class HyperTest {
    private static void check(boolean ok,String message) {
        if (!ok) throw new AssertionError(message);
    }

    private static void legacy() {
        // Produced by 1.0, with a higher previous record, sound off and only slot 1 left.
        String old="1:42:0:5:9:526:0:0:4:1100000010000000000000000000000000000000000000330000003300000033:3145074660";
        Game g=Game.restore(old);
        check(g!=null && !g.hyper && old.equals(g.save()) && !g.sound && g.haptics,"legacy roundtrip");
        check(g.piece(0)==null && g.piece(2)==null && g.piece(1)==Pieces.ALL[20],"old hand");
        check(g.place(1,3,3)!=null && g.dealt()==6 && g.score==13 && g.best==526,"continue classic");
        for (int i=0;i<3;i++) check(g.piece(i)==Pieces.ALL[Pieces.at(42,3+i)],"next classic hand");
    }

    private static void legacyHyper() {
        // Captured from 1.1. The first two slots are identical squares, one already used.
        String old="H:15:0:1:9:678:0:1:5:"+"00000000000000000000000000000000"+
                "00000000000000000000000000000000:1:0:573214190";
        Game g=Game.restore(old);
        check(g!=null && g.paused && g.hyper && !g.sound && g.best==678,"old Hyper");
        check(g.piece(0)==null && g.piece(1)==Pieces.ALL[11] && g.piece(2)==Pieces.ALL[2]
                && g.color(1)==5 && g.color(2)==1,"old tray");
        g.paused=false;
        String migrated=g.save();
        check(migrated.startsWith("H2:") && migrated.contains(":11:11:2:"),"explicit mapped IDs");
        check(Game.restore(migrated.replace(":11:11:2:",":11:10:2:"))==null,"tampered tray");
        g=Game.restore(migrated);
        check(g.place(2,0,0).points==2 && g.grace && g.combo==1,"old combo carry");
        g=Game.restore(g.save());
        check(g.piece(1)==Pieces.ALL[11] && g.piece(2)==null,"no mid-tray reroll");
        check(g.place(1,2,0).points==4 && g.cells[11]==5 && g.score==15 && g.combo==0,"square stays");
        int[] next=HyperDealer.deal(15,3,g.cells);
        for(int i=0;i<3;i++) check(g.piece(i)==Pieces.ALL[next[i]],"first new full tray");
        check(g.dealt()==6 && g.best==678,"retain high score");
    }

    private static void checkBag() {
        int[] counts={3,3,3,3,3,1,1,1,1,1,1,3};
        for (int seed=-40;seed<=40;seed++) {
            for (int b=0;b<10;b++) {
                int[] seen=new int[12];
                for(int i=0;i<24;i++) seen[Pieces.legacyHyperAt(seed,b*24+i)]++;
                check(Arrays.equals(counts,seen),"legacy mapping");
            }
        }
        int[] seen=new int[Pieces.ALL.length];
        for (int i=0;i<1200;i++) {
            int[] ids=HyperDealer.deal(i,0,new int[64]);
            check(Arrays.equals(ids,HyperDealer.deal(i,0,new int[64])),"seed determinism");
            for (int id:ids) seen[id]++;
        }
        for (int n:seen) check(n>40,"missing shape in Hyper");
    }

    private static Game firstSingle() {
        for (int i=0;;i++) {
            Game g=new Game(i,true);
            if (g.piece(0)==Pieces.ALL[0]) return g;
        }
    }

    private static void crossAndCorners() {
        Game g=firstSingle();
        for (int i=0;i<8;i++) {
            if (i!=3) g.cells[i+24]=g.cells[8*i+3]=1;
        }
        g.cells[18]=g.cells[20]=g.cells[34]=g.cells[36]=2;
        String old=g.save();
        Game.Clears c=g.previewClears(0,3,3);
        check(g.save().equals(old) && c.count()==2,"only crossing lines in preview");
        check(g.place(0,3,3).points==41 && g.lines==2,"cross bonus");
        check(Arrays.stream(g.cells).sum()==8,"only lines removed");
        g=firstSingle();
        g.cells[54]=g.cells[55]=g.cells[62]=2;
        check(g.preview(0,7,7)==0 && g.place(0,7,7).points==1 && g.cells[63]!=0,"square stays");
        Game next=g.restart(84);
        check(next.hyper && next.score==0 && next.best==1,"Hyper restart");
        for (int i=0;i<64;i++) if ((i/8+i%8)%2==1) next.cells[i]=7;
        for (int i=0;i<3;i++) if (next.piece(i)==Pieces.ALL[0]) next.place(i,i,i);
        check(next.over() && Game.restore(next.save()).over(),"real Hyper terminal position");
    }

    // Same random legal-placement policy in each mode. Recompute the clear union
    // and points independently, including overlaps and a quiet move in a streak.
    private static double simulate(boolean hyper) {
        Random random=new Random(98765);
        int moves=0, events=0, maxStreak=0, spare=0;
        for (int run=0;run<500;run++) {
            Game g=new Game(random.nextLong(),hyper);
            long score=0, lines=0;
            int last=-10, combo=0;
            for (int turn=0;turn<300 && !g.over();turn++) {
                int pick=-1, count=0;
                for (int i=0;i<192;i++)
                    if (g.fits(i/64,i%8,i%64/8) && random.nextInt(++count)==0) pick=i;
                int slot=pick/64, pos=pick%64;
                Pieces.Shape s=g.piece(slot);
                int[] cells=g.cells.clone();
                for(int i=0;i<s.x.length;i++) cells[pos+8*s.y[i]+s.x[i]]=g.color(slot);
                boolean[] clear=new boolean[64];
                int n=0;
                for(int j=0;j<8;j++) {
                    boolean row=true,col=true;
                    for (int i=0;i<8;i++) {
                        row &= cells[j*8+i]!=0;
                        col &= cells[i*8+j]!=0;
                    }
                    if (row) { n++; Arrays.fill(clear,j*8,j*8+8,true); }
                    if (col) { n++; for(int i=0;i<8;i++) clear[i*8+j]=true; }
                }
                for(int j=0;j<64;j++) if (clear[j]) cells[j]=0;
                if (n>0) {
                    if (hyper && turn==last+2) spare++;
                    combo++;
                    events++;
                    last=turn;
                    maxStreak=Math.max(maxStreak,combo);
                } else if (turn-last>(hyper ? 1 : 0)) combo=0;
                score+=s.x.length+combo*(10*n*n);
                lines+=n;
                Game.Clears preview=g.previewClears(slot,pos%8,pos/8);
                check(preview.count()==n,"prediction");
                g.place(slot,pos%8,pos/8);
                String saved=g.save();
                if (turn%3==2 && boards.size()<12000) boards.add(g.cells.clone());
                g=Game.restore(saved);
                check(g!=null && g.hyper==hyper && g.save().equals(saved),"restore");
                check(g.combo==combo && g.score==score && g.lines==lines &&
                        Arrays.equals(g.cells,cells),"scoring or clear regression");
                moves++;
            }
        }
        if (hyper) check(spare>0 && maxStreak>2,"chain coverage");
        System.out.println((hyper ? "Hyper" : "Classic")+" random play: "+moves+" placements, "
                +events+" clearing moves, longest streak "+maxStreak);
        return (double)events/moves;
    }

    private static final java.util.List<int[]> boards=new java.util.ArrayList<>();

    private static long remove(long b) {
        long removed=0;
        for (int i=0;i<8;i++) {
            long row=255L<<(8*i),col=0x0101010101010101L<<i;
            if ((b & row)==row) removed|=row;
            if ((b & col)==col) removed|=col;
        }
        return removed;
    }

    // Exhaustive independent check for at least one route, including line clears.
    private static boolean possible(long b,int[] ids,int left) {
        for(int i=0;i<3;i++) if ((left & (1<<i))!=0) {
            Pieces.Shape s=Pieces.ALL[ids[i]];
            for(int y=0;y<=8-s.h;y++) for(int x=0;x<=8-s.w;x++) {
                long after=b;
                boolean fits=true;
                for(int j=0;j<s.x.length;j++) {
                    long tile=1L << (8*(y+s.y[j])+x+s.x[j]);
                    if ((b & tile)!=0) { fits=false; break; }
                    after|=tile;
                }
                if (!fits) continue;
                int next=left ^ (1<<i);
                if (next==0 || possible(after & ~remove(after),ids,next)) return true;
            }
        }
        return false;
    }

    private static final class Sample {
        int routes,stuck,clear,legal,large;
        void add(int[] cells,int[] ids) {
            long b=0;
            for (int i=0;i<64;i++) if (cells[i]!=0) b|=1L<<i;
            int fits=0;
            boolean line=false;
            for (int id:ids) {
                Pieces.Shape s=Pieces.ALL[id];
                if (s.x.length>=5) large++;
                for(int y=0;y<=8-s.h;y++) for(int x=0;x<=8-s.w;x++) {
                    long mask=0;
                    for(int j=0;j<s.x.length;j++) mask|=1L<<(8*(y+s.y[j])+x+s.x[j]);
                    if ((mask & b)!=0) continue;
                    fits++;
                    long removed=remove(mask|b);
                    check(removed==HyperDealer.cleared(mask|b),"line evaluator");
                    if (removed!=0) line=true;
                }
            }
            if (fits==0) stuck++;
            legal+=fits;
            if (line) clear++;
            if (possible(b,ids,7)) routes++;
        }
        void report(String label) {
            System.out.println(label+" legal moves "+legal+", playable through "+routes+
                    ", instant clear available "+clear+", stuck "+stuck+", large shapes "+large);
        }
    }

    private static void tightBoards() {
        // Only a single tile can fit. A fixed sample of four trays can miss it entirely.
        int[] checker=new int[64];
        for (int i=0;i<64;i++) checker[i]=(i/8+i%8)%2;
        int fits=0;
        for (int seed=0;seed<256;seed++) {
            int[] tray=HyperDealer.deal(seed,27,checker);
            boolean offered=Arrays.stream(tray).anyMatch(id->id==0);
            boolean sampled=Arrays.stream(Pieces.candidates(seed,27),0,12).anyMatch(id->id==0);
            check(offered==sampled,"fixed sample, no rerolls");
            if (offered) fits++;
        }
        check(fits>0 && fits<256,"genuine blocked hands");
    }

    private static void compare() {
        // Equal numbers of early, middle and crowded positions reached in actual runs.
        Random rng=new Random(2026);
        java.util.Collections.shuffle(boards,rng);
        int[] bins=new int[3];
        Sample uniform=new Sample(),hyper=new Sample();
        int[] seen=new int[Pieces.ALL.length];
        for (int[] cells:boards) {
            int filled=0;
            for (int c:cells) if (c!=0) filled++;
            int bin=filled<20 ? 0 : filled<32 ? 1 : 2;
            if (bins[bin]>=300) continue;
            bins[bin]++;
            long seed=rng.nextLong();
            int[] tray=HyperDealer.deal(seed,0,cells);
            int[] raw={Pieces.at(seed,0),Pieces.at(seed,1),Pieces.at(seed,2)};
            uniform.add(cells,raw);
            hyper.add(cells,tray);
            for (int id:tray) seen[id]++;
        }
        for (int n:bins) check(n==300,"comparison coverage");
        for (int n:seen) check(n>0,"full catalog on played boards");
        System.out.println("900 paired positions, 300 per occupancy band");
        uniform.report("Uniform");
        hyper.report("Hyper");
        check(hyper.legal>uniform.legal && hyper.routes>uniform.routes && hyper.clear>uniform.clear,
                "expected easier trays");
        check(hyper.routes<900 && hyper.stuck>0 && hyper.large>300,"no guaranteed rescue or tiny-only bias");
    }

    public static void main(String[] args) {
        legacy();
        legacyHyper();
        checkBag();
        crossAndCorners();
        check(simulate(true)>simulate(false),"clear frequency");
        tightBoards();
        compare();
        System.out.println("HyperTest passed.");
    }
}
