package io.github.rebehzat.fossblast;

/** Once per new Hyper tray. Each bit represents a cell, starting at the top left. */
final class HyperDealer {
    private static final long[][] PLACEMENTS = placements();
    private static final int[][] ORDERS = {
        {0,1,2},{0,2,1},{1,0,2},{1,2,0},{2,0,1},{2,1,0}
    };

    private static long[][] placements() {
        long[][] table=new long[Pieces.ALL.length][];
        for (int id=0;id<table.length;id++) {
            Pieces.Shape s=Pieces.ALL[id];
            long pattern=0;
            for (int i=0;i<s.x.length;i++) pattern |= 1L << (8*s.y[i]+s.x[i]);
            long[] positions=table[id]=new long[(9-s.w)*(9-s.h)];
            int at=0;
            for (int y=0;y<=8-s.h;y++)
                for (int x=0;x<=8-s.w;x++) positions[at++]=pattern << (8*y+x);
        }
        return table;
    }

    // Fold adjacent bits to find full rows, and adjacent bytes to find full columns.
    static long cleared(long board) {
        long rows=board & (board >>> 1);
        rows &= rows >>> 2;
        rows &= rows >>> 4;
        long cols=board & (board >>> 8);
        cols &= cols >>> 16;
        cols &= cols >>> 32;
        return (rows & 0x0101010101010101L)*255 | (cols & 255)*0x0101010101010101L;
    }

    // A witness is enough. Try each order, taking a clearing placement when possible.
    // Failure here is only a ranking signal. The normal game rules decide game over.
    private static boolean route(long board,int[] ids,int start) {
        for (int[] order:ORDERS) {
            long b=board;
            int placed=0;
            for (int slot:order) {
                long pick=0, remove=0;
                for (long mask:PLACEMENTS[ids[start+slot]]) {
                    if ((b & mask)!=0) continue;
                    if (pick==0) pick=mask;
                    remove=cleared(b | mask);
                    if (remove!=0) { pick=mask; break; }
                }
                if (pick==0) break;
                b=(b | pick) & ~remove;
                placed++;
            }
            if (placed==3) return true;
        }
        return false;
    }

    private static int rank(long board,int[] ids,int start) {
        int points=0;
        boolean line=false;
        for (int i=start;i<start+3;i++) {
            int fits=0;
            for (long mask:PLACEMENTS[ids[i]]) {
                if ((mask & board)!=0) continue;
                fits++;
                if (!line && cleared(board | mask)!=0) line=true;
                if (line && fits>=5) break;
            }
            // Cap the mobility bonus so a tiny piece doesn't dominate on open boards.
            if (fits>0) points+=12+Math.min(5,fits);
        }
        return points+(line ? 16 : 0)+(points>0 && route(board,ids,start) ? 25 : 0);
    }

    static int[] deal(long seed,long first,int[] cells) {
        long board=0;
        for (int i=0;i<64;i++) if (cells[i]!=0) board |= 1L << i;
        int[] ids=Pieces.candidates(seed,first);
        int winner=0,best=-1;
        // The shuffled order breaks ties. Never extend the search to force a rescue.
        for (int i=0;i<12;i+=3) {
            int score=rank(board,ids,i);
            if (score>best) { winner=i; best=score; }
        }
        return new int[]{ids[winner],ids[winner+1],ids[winner+2]};
    }
}
