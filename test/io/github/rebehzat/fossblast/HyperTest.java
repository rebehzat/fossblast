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

    private static void checkBag() {
        int[] counts={3,3,3,3,3,1,1,1,1,1,1,3};
        for (int seed=-40;seed<=40;seed++) {
            for (int b=0;b<10;b++) {
                int[] seen=new int[12];
                for(int i=0;i<24;i++) {
                    int id=Pieces.hyperAt(seed,b*24+i);
                    seen[id]++;
                    check(Pieces.ALL[id].x.length<=4,"large shape in Hyper");
                }
                check(Arrays.equals(counts,seen),"Hyper bag composition");
            }
        }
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
        check(g.save().equals(old) && c.count()==6 && c.squares==4,"preview of four squares and two lines");
        check(g.place(0,3,3).points==61 && g.lines==2 && g.squares==4,"cross bonus");
        check(Arrays.equals(g.cells,new int[64]),"overlap union");
        g=firstSingle();
        g.cells[54]=g.cells[55]=g.cells[62]=2;
        check(g.place(0,7,7).points==6 && g.cells[63]==0,"last bit of board");
        Game next=g.restart(84);
        check(next.hyper && next.score==0 && next.best==6 && next.squares==0,"Hyper restart");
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
            long score=0, squares=0, lines=0;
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
                int n=0, m=0;
                for(int j=0;j<8;j++) {
                    boolean row=true,col=true;
                    for (int i=0;i<8;i++) {
                        row &= cells[j*8+i]!=0;
                        col &= cells[i*8+j]!=0;
                    }
                    if (row) { n++; Arrays.fill(clear,j*8,j*8+8,true); }
                    if (col) { n++; for(int i=0;i<8;i++) clear[i*8+j]=true; }
                }
                if (hyper) for (int j=9;j<64;j++) {
                    if (j%8==0 || cells[j]==0 || cells[j-1]==0 || cells[j-8]==0 || cells[j-9]==0) continue;
                    m++;
                    clear[j]=clear[j-1]=clear[j-8]=clear[j-9]=true;
                }
                for(int j=0;j<64;j++) if (clear[j]) cells[j]=0;
                if (n+m>0) {
                    if (hyper && turn==last+2) spare++;
                    combo++;
                    events++;
                    last=turn;
                    maxStreak=Math.max(maxStreak,combo);
                } else if (turn-last>(hyper ? 1 : 0)) combo=0;
                score+=s.x.length+combo*(10*n*n+5*m);
                lines+=n;
                squares+=m;
                Game.Clears preview=g.previewClears(slot,pos%8,pos/8);
                check(preview.squares==m && preview.count()==n+m,"prediction");
                g.place(slot,pos%8,pos/8);
                String saved=g.save();
                g=Game.restore(saved);
                check(g!=null && g.hyper==hyper && g.save().equals(saved),"restore");
                check(g.combo==combo && g.score==score && g.squares==squares && g.lines==lines &&
                        Arrays.equals(g.cells,cells),"scoring or clear regression");
                moves++;
            }
        }
        if (hyper) check(spare>0 && maxStreak>2,"chain coverage");
        System.out.println((hyper ? "Hyper" : "Classic")+" random play: "+moves+" placements, "
                +events+" clearing moves, longest streak "+maxStreak);
        return (double)events/moves;
    }

    public static void main(String[] args) {
        legacy();
        checkBag();
        crossAndCorners();
        check(simulate(true)>simulate(false),"clear frequency");
        System.out.println("HyperTest passed.");
    }
}
