package io.github.rebehzat.fossblast;

import java.util.Arrays;
import java.util.Random;

/** Dependency-free rules and full-run tests. Never call Android. */
public final class GameTest {
    private static void check(boolean value, String reason) {
        if (!value) throw new AssertionError(reason);
    }

    private static Game first(String shape) {
        for (long i=0;i<5000;i++) {
            Game game=new Game(i);
            if (game.piece(0).name.equals(shape)) return game;
        }
        throw new AssertionError("missing "+shape);
    }

    private static void crosses() {
        Game game=first("Single");
        for (int j=0;j<8;j++) {
            if (j!=2) game.cells[j+24]=3;
            if (j!=3) game.cells[8*j+2]=4;
        }
        game.cells[63]=2;
        String old=game.save();
        int expected=8|1024;
        check(game.preview(0,2,3)==expected && game.save().equals(old),"preview mutated run");
        Game.Move r=game.place(0,2,3);
        check(r.mask==expected && r.points==41 && game.lines==2 && game.combo==1,"intersection score");
        check(r.beforeClear[26]!=0 && game.cells[26]==0 && game.cells[63]==2,"intersection");
        for (int j=0;j<63;j++) check(game.cells[j]==0,"clear union");
        // Engineer consecutive single-line clears with a known shape.
        game=first("Square of 4");
        for (int i=0;i<6;i++) game.cells[56+i]=1;
        game.combo=2;
        game.lines=2;
        check(game.place(0,6,6).points==34 && game.combo==3,"combo multiplier");
        check(game.cells[54]>0 && game.cells[55]>0 && game.cells[63]==0,"survivors");
        check(game.place(1,0,0)!=null && game.combo==0,"combo break");
        game=first("Big square of 9");
        for (int i=0;i<64;i++) if ((i/8>=5) != (i%8>=5)) game.cells[i]=1;
        check(game.place(0,5,5).points==369 && game.lines==6,"six simultaneous");
        check(Arrays.equals(game.cells,new int[64]),"full clear");
    }

    private static void stateAndBounds() {
        Game game=first("Square of 4");
        String before=game.save();
        check(game.place(-1,0,0)==null && game.place(3,0,0)==null,"slot bounds");
        check(game.place(0,-1,0)==null && game.place(0,0,-1)==null,"negative coordinates");
        check(game.place(0,7,0)==null && game.place(0,0,7)==null,"far edge");
        check(game.place(0,Integer.MAX_VALUE,0)==null && game.save().equals(before),"invalid mutation");
        game.paused=true;
        check(game.place(0,3,3)==null,"paused");
        game.paused=false;
        game.place(0,0,0);
        check(game.place(0,2,2)==null,"slot reused");
        check(game.place(1,0,0)==null,"overlap");
        game.sound=false;
        game.haptics=false;
        game.paused=true;
        String data=game.save();
        Game copy=Game.restore(data);
        check(copy!=null && copy.save().equals(data) && copy.piece(0)==null,"roundtrip");
        check(Game.restore(null)==null && Game.restore("nonsense")==null &&
            Game.restore(data+"1")==null && Game.restore(data.substring(2))==null,"corruption");
        Game restart=copy.restart(45);
        check(restart.best==4 && restart.score==0 && !restart.paused && restart.dealt()==3 &&
            !restart.haptics && !restart.sound && restart.seed==45 && !restart.over(),"restart");
        game=first("Single");
        for (int i=0;i<64;i++) if ((i%8+i/8)%2==1) game.cells[i]=2;
        check(!game.over() && !game.playable(1) && !game.playable(2),"only one fits");
        game.place(0,2,2);
        check(game.over() && Game.restore(game.save()).over(),"no fits with two unused");
    }

    private static boolean legal(int[] board, Pieces.Shape piece,int col,int row) {
        if (piece==null) return false;
        for (int i=0;i<piece.x.length;i++) {
            int x=col+piece.x[i], y=row+piece.y[i];
            if (x>=8 || y>=8 || board[x+y*8]!=0) return false;
        }
        return true;
    }

    private static void simulate() {
        Random random=new Random(98765);
        int moves=0, lines=0, hands=0;
        for (int run=0;run<500;run++) {
            Game g=new Game(random.nextLong());
            boolean[] used=new boolean[3];
            int[] cells=new int[64];
            int combo=0;
            long score=0;
            for (int turn=0;;turn++) {
                int selected=-1, count=0;
                for (int slot=0;slot<3;slot++) {
                    int draw=turn-turn%3+slot;
                    Pieces.Shape expected=used[slot] ? null : Pieces.ALL[Pieces.at(g.seed,draw)];
                    check(g.piece(slot)==expected,"draw depends on play");
                    for (int j=0;j<64;j++) {
                        boolean ok=legal(cells,expected,j%8,j/8);
                        check(g.fits(slot,j%8,j/8)==ok,"fit disagreement");
                        if (ok && random.nextInt(++count)==0) selected=64*slot+j;
                    }
                }
                check(g.over()==(count==0),"premature or missed game over");
                if (count==0) break;
                int slot=selected/64, pos=selected%64;
                Pieces.Shape s=g.piece(slot);
                for (int i=0;i<s.x.length;i++) cells[pos+8*s.y[i]+s.x[i]]=g.color(slot);
                boolean[] clear=new boolean[64];
                int n=0;
                for (int direction=0;direction<2;direction++) {
                    for (int line=0;line<8;line++) {
                        int start=direction==0 ? 8*line : line, step=direction==0 ? 1 : 8;
                        boolean full=true;
                        for (int k=0;k<8;k++) full &= cells[start+step*k]!=0;
                        if (!full) continue;
                        n++;
                        for (int k=0;k<8;k++) clear[start+step*k]=true;
                    }
                }
                combo=n==0 ? 0 : combo+1;
                lines+=n;
                score+=s.x.length+10*n*n*combo;
                for (int k=0;k<64;k++) if (clear[k]) cells[k]=0;
                used[slot]=true;
                if (turn%3==2) { Arrays.fill(used,false); hands++; }
                Game.Move result=g.place(slot,pos%8,pos/8);
                check(result!=null && Integer.bitCount(result.mask)==n && g.score==score &&
                    g.best==score && Arrays.equals(cells,g.cells),"result disagreement");
                g=Game.restore(g.save());
                check(g!=null && g.combo==combo,"cannot resume");
                moves++;
            }
        }
        System.out.println("Reference simulation passed, 500 full runs, "+moves+" placements, "
                +hands+" refills, "+lines+" cleared lines.");
    }

    // A repeatable long game. Prefer clears and edges to exercise many bag boundaries.
    private static void longRun() {
        Game g=new Game(428);
        int turns=0;
        while (!g.over() && turns<400) {
            int best=-1, grade=-1;
            for (int candidate=0;candidate<192;candidate++) {
                int slot=candidate/64, x=candidate%8, y=candidate%64/8;
                if (!g.fits(slot,x,y)) continue;
                Pieces.Shape s=g.piece(slot);
                int edges=0;
                for (int j=0;j<s.x.length;j++) {
                    int ax=x+s.x[j], ay=y+s.y[j], k=ax+ay*8;
                    if (ax==0 || g.cells[k-1]!=0) edges++;
                    if (ax==7 || g.cells[k+1]!=0) edges++;
                    if (ay==0 || g.cells[k-8]!=0) edges++;
                    if (ay==7 || g.cells[k+8]!=0) edges++;
                }
                int weight=100*Integer.bitCount(g.preview(slot,x,y))+5*edges+2*s.x.length;
                if (weight>grade) { grade=weight; best=candidate; }
            }
            check(g.place(best/64,best%8,best%64/8)!=null,"long game move");
            g=Game.restore(g.save());
            turns++;
        }
        check(g.over() && turns==332 && g.lines==166 && g.score==4001,"long game regression");
        System.out.println("Long run passed, 332 moves and 166 lines across ten shuffled bags.");
    }

    public static void main(String[] args) {
        int[] vector={5,20,29,12,28,30,31,7,33,27,10,35,15,21,26,24,8,0,22,
                      4,2,17,3,23,9,11,16,18,32,34,1,13,6,14,25,19,16};
        for (int i=0;i<vector.length;i++) check(Pieces.at(42L,i)==vector[i],"bag vector");
        crosses();
        stateAndBounds();
        simulate();
        longRun();
        System.out.println("GameTest passed.");
    }
}
