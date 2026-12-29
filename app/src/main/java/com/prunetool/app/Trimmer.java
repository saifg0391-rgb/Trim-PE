package com.prunetool.app;

import java.io.*;
import java.util.*;
import java.util.zip.*;

/** Reads a Bedrock LevelDB, drops data outside the area, writes a new database. */
public class Trimmer {
    private static class Item { long seq; byte[] value; Item(long s, byte[] v) { seq = s; value = v; } }
    public interface Progress { void update(String step, int percent); }
    private Progress progress;
    private int portals, orphans;
    private final Map<String, Item> data = new HashMap<String, Item>();
    private static class Buf {
        final byte[] b; int p;
        Buf(byte[] bytes) { b = bytes; }
        long var() { long r = 0; for (int s = 0; ; s += 7) { int c = b[p++] & 255; r |= (long) (c & 127) << s; if (c < 128) return r; } }
        byte[] take(int n) { byte[] r = Arrays.copyOfRange(b, p, p + n); p += n; return r; }
        byte[] slice() { return take((int) var()); }
    }

    private static long le(byte[] b, int at, int n) {
        long r = 0;
        for (int i = n - 1; i >= 0; i--) r = r << 8 | (b[at + i] & 255);
        return r;
    }
    private static String str(byte[] b) throws IOException { return new String(b, "ISO-8859-1"); }
    private static byte[] read(File f) throws IOException {
        byte[] b = new byte[(int) f.length()];
        DataInputStream in = new DataInputStream(new FileInputStream(f));
        try { in.readFully(b); } finally { in.close(); }
        return b;
    }

    private static List<byte[]> records(byte[] b) {
        List<byte[]> out = new ArrayList<byte[]>();
        ByteArrayOutputStream part = new ByteArrayOutputStream();
        int p = 0;
        while (p + 7 <= b.length) {
            int left = 32768 - p % 32768;
            if (left < 7) { p += left; continue; }
            int len = (int) le(b, p + 4, 2), type = b[p + 6];
            if (type == 0 || p + 7 + len > b.length) break;
            if (type <= 2) part.reset();
            part.write(b, p + 7, len);
            if (type == 1 || type == 4) out.add(part.toByteArray());
            p += 7 + len;
        }
        return out;
    }

    private void add(String key, long seq, byte[] value) {
        Item old = data.get(key);
        if (old == null || seq >= old.seq) data.put(key, new Item(seq, value));
    }

    private static byte[] block(byte[] file, Buf handle) throws IOException {
        int off = (int) handle.var(), size = (int) handle.var();
        int type = file[off + size];
        byte[] raw = Arrays.copyOfRange(file, off, off + size);
        if (type == 0) return raw;
        if (type != 2 && type != 4) throw new IOException("Unsupported compression " + type);
        Inflater inf = new Inflater(type == 4);
        inf.setInput(Arrays.copyOf(raw, size + (type == 4 ? 1 : 0)));
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] tmp = new byte[8192];
        try {
            while (!inf.finished()) {
                int n = inf.inflate(tmp);
                if (n == 0 && !inf.finished()) throw new IOException("Damaged block");
                out.write(tmp, 0, n);
            }
        } catch (DataFormatException e) { throw new IOException("Damaged block"); }
        finally { inf.end(); }
        return out.toByteArray();
    }

    private static List<byte[][]> entries(byte[] block) {
        List<byte[][]> out = new ArrayList<byte[][]>();
        int end = block.length - 4 - 4 * (int) le(block, block.length - 4, 4);
        Buf in = new Buf(block);
        byte[] last = new byte[0];
        while (in.p < end) {
            int shared = (int) in.var(), extra = (int) in.var(), len = (int) in.var();
            byte[] key = Arrays.copyOf(last, shared + extra);
            System.arraycopy(in.take(extra), 0, key, shared, extra);
            out.add(new byte[][] { key, in.take(len) });
            last = key;
        }
        return out;
    }

    private void load(File db) throws IOException {
        Set<Long> tables = new HashSet<Long>();
        long log = 0, prev = 0;
        for (byte[] rec : records(read(new File(db, str(read(new File(db, "CURRENT"))).trim())))) {
            Buf in = new Buf(rec);
            while (in.p < rec.length) {
                int tag = (int) in.var();
                if (tag == 1) in.slice();
                else if (tag == 2) log = in.var();
                else if (tag == 9) prev = in.var();
                else if (tag == 3 || tag == 4) in.var();
                else if (tag == 5) { in.var(); in.slice(); }
                else if (tag == 6) { in.var(); tables.remove(in.var()); }
                else if (tag == 7) { in.var(); tables.add(in.var()); in.var(); in.slice(); in.slice(); }
                else throw new IOException("Unknown manifest tag " + tag);
            }
        }
        int done = 0;
        for (long n : tables) {
            progress.update("Reading database", 100 * done++ / tables.size());
            File f = new File(db, String.format(Locale.US, "%06d.ldb", n));
            if (!f.isFile()) f = new File(db, String.format(Locale.US, "%06d.sst", n));
            byte[] t = read(f);
            Buf footer = new Buf(Arrays.copyOfRange(t, t.length - 48, t.length));
            footer.var(); footer.var();
            for (byte[][] index : entries(block(t, footer))) {
                for (byte[][] e : entries(block(t, new Buf(index[1])))) {
                    int n8 = e[0].length - 8;
                    long meta = le(e[0], n8, 8);
                    add(str(Arrays.copyOf(e[0], n8)), meta >>> 8, (meta & 255) == 1 ? e[1] : null);
                }
            }
        }
        File[] files = db.listFiles();
        for (File f : files) {
            if (!f.getName().matches("\\d+\\.log")) continue;
            long n = Long.parseLong(f.getName().replace(".log", ""));
            if (n < log && n != prev) continue;
            for (byte[] rec : records(read(f))) {
                Buf in = new Buf(rec);
                long seq = le(rec, 0, 8);
                int count = (int) le(rec, 8, 4);
                in.p = 12;
                for (int i = 0; i < count; i++) {
                    int type = rec[in.p++];
                    String key = str(in.slice());
                    add(key, seq + i, type == 1 ? in.slice() : null);
                }
            }
        }
    }

    /** area[dimension] = {x1, z1, x2, z2} in blocks, or null to leave that dimension alone. */
    private static boolean outside(byte[] k, int at, int dim, int[][] area) {
        if (dim < 0 || dim > 2 || area[dim] == null) return false;
        int x = (int) le(k, at, 4), z = (int) le(k, at + 4, 4);
        int[] a = area[dim];
        return x < Math.min(a[0], a[2]) >> 4 || x > Math.max(a[0], a[2]) >> 4
                || z < Math.min(a[1], a[3]) >> 4 || z > Math.max(a[1], a[3]) >> 4;
    }

    private int trim(int[][] area) throws IOException {
        List<String> drop = new ArrayList<String>();
        for (Map.Entry<String, Item> e : data.entrySet()) {
            String s = e.getKey();
            if (e.getValue().value == null) { drop.add(s); continue; }
            byte[] k = s.getBytes("ISO-8859-1");
            int n = k.length;
            if (s.startsWith("digp") && (n == 12 || n == 16)) {
                if (outside(k, 4, n == 12 ? 0 : (int) le(k, 12, 4), area)) drop.add(s);
            } else if ((n == 9 || n == 10 || n == 13 || n == 14) && !s.startsWith("map_")
                    && !s.startsWith("player") && !s.startsWith("VILLAGE_")) {
                int tag = k[n < 13 ? 8 : 12];
                if (((tag >= 43 && tag <= 65) || tag == 118)
                        && outside(k, 0, n < 13 ? 0 : (int) le(k, 8, 4), area)) drop.add(s);
            }
        }
        List<String> actors = new ArrayList<String>();
        for (String s : drop) {
            Item item = data.get(s);
            if (s.startsWith("digp") && item.value != null)
                for (int i = 0; i + 8 <= item.value.length; i += 8)
                    actors.add("actorprefix" + str(Arrays.copyOfRange(item.value, i, i + 8)));
        }
        drop.addAll(actors);
        progress.update("Cleaning entities", 0);
        Set<String> gone = new HashSet<String>(drop);
        Set<String> used = new HashSet<String>();
        for (Map.Entry<String, Item> e : data.entrySet()) {
            byte[] v = e.getValue().value;
            if (v == null || !e.getKey().startsWith("digp") || gone.contains(e.getKey())) continue;
            for (int i = 0; i + 8 <= v.length; i += 8)
                used.add("actorprefix" + str(Arrays.copyOfRange(v, i, i + 8)));
        }
        for (String s : data.keySet())
            if (s.startsWith("actorprefix") && !used.contains(s) && !gone.contains(s)) { drop.add(s); orphans++; }
        progress.update("Cleaning portals", 0);
        Item p = data.get("portals");
        if (p != null && p.value != null) p.value = prunePortals(p.value, area);
        int removed = 0;
        for (String s : drop) {
            Item item = data.remove(s);
            if (item != null && item.value != null) removed++;
        }
        return removed;
    }

    private static void skip(Buf in, int type) throws IOException {
        if (type == 1) in.p += 1;
        else if (type == 2) in.p += 2;
        else if (type == 3 || type == 5) in.p += 4;
        else if (type == 4 || type == 6) in.p += 8;
        else if (type == 8) { int n = (int) le(in.b, in.p, 2); in.p += 2 + n; }
        else if (type == 7 || type == 11 || type == 12) {
            int n = (int) le(in.b, in.p, 4);
            in.p += 4 + n * (type == 7 ? 1 : type == 11 ? 4 : 8);
        } else if (type == 9) {
            int inner = in.b[in.p++], n = (int) le(in.b, in.p, 4);
            in.p += 4;
            for (int i = 0; i < n; i++) skip(in, inner);
        } else if (type == 10) {
            int t;
            while ((t = in.b[in.p++]) != 0) { skip(in, 8); skip(in, t); }
        } else throw new IOException("Unknown NBT tag " + type);
    }

    private byte[] prunePortals(byte[] v, int[][] area) throws IOException {
        byte[] marker = "\t\r\000PortalRecords\n".getBytes("ISO-8859-1");
        int at = str(v).indexOf(str(marker));
        if (at < 0) return v;
        int countAt = at + marker.length, count = (int) le(v, countAt, 4), kept = 0;
        Buf in = new Buf(v);
        in.p = countAt + 4;
        ByteArrayOutputStream keep = new ByteArrayOutputStream();
        for (int i = 0; i < count; i++) {
            int start = in.p, dim = -1, t;
            Integer x = null, z = null;
            while ((t = v[in.p++]) != 0) {
                int len = (int) le(v, in.p, 2);
                String name = str(Arrays.copyOfRange(v, in.p + 2, in.p + 2 + len));
                in.p += 2 + len;
                if (t == 3 && name.equals("DimId")) dim = (int) le(v, in.p, 4);
                if (t == 3 && name.equals("TpX")) x = (int) le(v, in.p, 4);
                if (t == 3 && name.equals("TpZ")) z = (int) le(v, in.p, 4);
                skip(in, t);
            }
            if (x != null && z != null && dim >= 0 && dim <= 2 && area[dim] != null) {
                byte[] c = new byte[8];
                for (int j = 0; j < 4; j++) { c[j] = (byte) ((x >> 4) >> 8 * j); c[4 + j] = (byte) ((z >> 4) >> 8 * j); }
                if (outside(c, 0, dim, area)) { portals++; continue; }
            }
            keep.write(v, start, in.p - start);
            kept++;
        }
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.write(v, 0, countAt);
        put(out, kept, 4);
        out.write(keep.toByteArray());
        out.write(v, in.p, v.length - in.p);
        return out.toByteArray();
    }

    /** One sorted, compressed table file (used by Optimize). */
    private static class Table {
        final OutputStream out; long pos;
        final ByteArrayOutputStream block = new ByteArrayOutputStream(), restarts = new ByteArrayOutputStream(),
                index = new ByteArrayOutputStream(), indexRestarts = new ByteArrayOutputStream();
        byte[] first, last;
        Table(File f) throws IOException { out = new BufferedOutputStream(new FileOutputStream(f)); }
        static void entry(ByteArrayOutputStream b, ByteArrayOutputStream r, byte[] k, byte[] v) throws IOException {
            put(r, b.size(), 4);
            b.write(0); var(b, k.length); var(b, v.length); b.write(k); b.write(v);
        }
        void add(byte[] k, byte[] v) throws IOException {
            if (first == null) first = k;
            last = k;
            entry(block, restarts, k, v);
            if (block.size() >= 16384) flush();
        }
        byte[] write(ByteArrayOutputStream b, ByteArrayOutputStream r) throws IOException {
            int count = r.size() / 4;
            if (count == 0) { put(r, 0, 4); count = 1; }
            b.write(r.toByteArray());
            put(b, count, 4);
            Deflater def = new Deflater(Deflater.BEST_COMPRESSION, true);
            def.setInput(b.toByteArray());
            def.finish();
            ByteArrayOutputStream z = new ByteArrayOutputStream();
            byte[] tmp = new byte[8192];
            while (!def.finished()) z.write(tmp, 0, def.deflate(tmp));
            def.end();
            byte[] c = z.toByteArray();
            out.write(c);
            out.write(4);
            put(out, crc(c, new byte[] {4}, 0, 1), 4);
            ByteArrayOutputStream handle = new ByteArrayOutputStream();
            var(handle, pos); var(handle, c.length);
            pos += c.length + 5;
            b.reset(); r.reset();
            return handle.toByteArray();
        }
        void flush() throws IOException {
            if (block.size() > 0) entry(index, indexRestarts, last, write(block, restarts));
        }
        long finish() throws IOException {
            flush();
            byte[] meta = write(new ByteArrayOutputStream(), new ByteArrayOutputStream());
            byte[] idx = write(index, indexRestarts);
            byte[] footer = new byte[40];
            System.arraycopy(meta, 0, footer, 0, meta.length);
            System.arraycopy(idx, 0, footer, meta.length, idx.length);
            out.write(footer);
            put(out, 0xdb4775248b80fb57L, 8);
            out.close();
            return pos + 48;
        }
    }

    private static int crc(byte[] head, byte[] b, int off, int len) {
        int c = -1;
        for (int i = -head.length; i < len; i++) {
            c ^= (i < 0 ? head[head.length + i] : b[off + i]) & 255;
            for (int j = 0; j < 8; j++) c = c >>> 1 ^ (0x82F63B78 & -(c & 1));
        }
        c = ~c;
        return ((c >>> 15) | (c << 17)) + 0xa282ead8;
    }

    private static void put(OutputStream o, long v, int n) throws IOException {
        for (int i = 0; i < n; i++) o.write((int) (v >>> (8 * i)));
    }
    private static void var(OutputStream o, long v) throws IOException {
        while (v >= 128) { o.write((int) (v | 128)); v >>>= 7; }
        o.write((int) v);
    }

    private static class Log {
        final OutputStream out; long pos;
        Log(File f) throws IOException { out = new BufferedOutputStream(new FileOutputStream(f)); }
        void add(byte[] r) throws IOException {
            int p = 0;
            boolean first = true;
            do {
                int left = 32768 - (int) (pos % 32768);
                if (left < 7) { out.write(new byte[left]); pos += left; left = 32768; }
                int n = Math.min(left - 7, r.length - p);
                boolean last = p + n == r.length;
                int type = first ? (last ? 1 : 2) : (last ? 4 : 3);
                put(out, crc(new byte[] { (byte) type }, r, p, n), 4);
                put(out, n, 2);
                out.write(type);
                out.write(r, p, n);
                p += n; pos += 7 + n; first = false;
            } while (p < r.length);
        }
    }

    private void save(File db, boolean optimize) throws IOException {
        db.mkdirs();
        ByteArrayOutputStream files = new ByteArrayOutputStream();
        long seq = 0, number = 4;
        List<String> keys = new ArrayList<String>(data.keySet());
        Collections.sort(keys);
        Log log = optimize ? null : new Log(new File(db, "000003.log"));
        Table table = null;
        for (int i = 0; i < keys.size(); i++) {
            if (i % 500 == 0) progress.update("Writing database", (int) (100L * i / keys.size()));
            byte[] k = keys.get(i).getBytes("ISO-8859-1"), v = data.get(keys.get(i)).value;
            ++seq;
            if (optimize) {
                if (table == null) table = new Table(new File(db, String.format(Locale.US, "%06d.ldb", number)));
                ByteArrayOutputStream ik = new ByteArrayOutputStream();
                ik.write(k); put(ik, seq << 8 | 1, 8);
                table.add(ik.toByteArray(), v);
                if (table.pos > 4000000 || i == keys.size() - 1) {
                    long size = table.finish();
                    files.write(7); files.write(6); var(files, number++); var(files, size);
                    var(files, table.first.length); files.write(table.first);
                    var(files, table.last.length); files.write(table.last);
                    table = null;
                }
            } else {
                ByteArrayOutputStream b = new ByteArrayOutputStream();
                put(b, seq, 8); put(b, 1, 4); b.write(1);
                var(b, k.length); b.write(k); var(b, v.length); b.write(v);
                log.add(b.toByteArray());
            }
        }
        if (log != null) log.out.close();
        ByteArrayOutputStream m = new ByteArrayOutputStream();
        byte[] name = "leveldb.BytewiseComparator".getBytes("ISO-8859-1");
        m.write(1); var(m, name.length); m.write(name);
        m.write(2); m.write(3); m.write(3); var(m, number); m.write(4); var(m, seq);
        m.write(files.toByteArray());
        Log manifest = new Log(new File(db, "MANIFEST-000002"));
        try { manifest.add(m.toByteArray()); } finally { manifest.out.close(); }
        OutputStream current = new FileOutputStream(new File(db, "CURRENT"));
        try { current.write("MANIFEST-000002\n".getBytes("ISO-8859-1")); } finally { current.close(); }
    }

    public static String run(File inDb, File outDb, int[][] area, boolean optimize, Progress p) throws IOException {
        Trimmer t = new Trimmer();
        t.progress = p;
        t.load(inDb);
        p.update("Removing chunks", 0);
        int removed = t.trim(area);
        t.save(outDb, optimize);
        return "Removed entries: " + removed + "\nLost entities: " + t.orphans + "\nPortals: " + t.portals;
    }
}
