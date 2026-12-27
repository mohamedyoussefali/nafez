package com.nafez.app;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;
import android.database.sqlite.SQLiteStatement;

import java.io.File;
import java.io.FileInputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.util.zip.GZIPInputStream;

/**
 * قاعدة الأدوية على الموبايل (SQLite) + استيرادها من ملف eg-drugs المضغوط.
 *
 * الاستيراد بيبني جدول جديد (drugs_new) وبيحوّله مكان القديم في ترانزاكشن واحدة،
 * فالنسخة القديمة بتفضل شغالة لحد ما الجديدة تخلص — مفيش لحظة بيبقى فيها مفيش بيانات.
 */
final class DrugDb extends SQLiteOpenHelper {

    static final String FILE = "drugs.db";
    static final int VER = 2;   // 2: مفتاح الصف بقى رقم الصف، وid الأصلي في src_id

    static final String COLS = "id,name,arabic,active,company,price,oldprice,barcode,barcode_valid,slug,units,description,uses,image,price_source,image_source,source,source_date,dwa_id,dwa_url";
    static final String[] COLS_ARRAY = COLS.split(",");
    static final String COLS_DDL =
            "id INTEGER PRIMARY KEY, name TEXT, arabic TEXT, active TEXT, company TEXT, price TEXT, " +
            "oldprice TEXT, barcode TEXT, barcode_valid TEXT, slug TEXT, units TEXT, description TEXT, " +
            "uses TEXT, image TEXT, price_source TEXT, image_source TEXT, source TEXT, source_date TEXT, " +
            "dwa_id TEXT, dwa_url TEXT, src_id TEXT";

    interface Progress { void progress(int done, int total, String phase); }

    static final class Result {
        int rows;
        long ms;
        String error;
        String source = "";
        String date = "";
        boolean ok() { return error == null && rows > 0; }
    }

    DrugDb(Context c) {
        super(c.getApplicationContext(), FILE, null, VER);
    }

    public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE drugs(" + COLS_DDL + ")");
        db.execSQL("CREATE TABLE meta(k TEXT PRIMARY KEY, v TEXT)");
        db.execSQL("CREATE INDEX idx_drugs_barcode ON drugs(barcode)");
        db.execSQL("CREATE INDEX idx_drugs_name ON drugs(name)");
    }

    public void onUpgrade(SQLiteDatabase db, int oldV, int newV) {
        // القاعدة بتتبني من الملف المدمج تاني، فبنمسح ونستورد من الأول
        db.execSQL("DROP TABLE IF EXISTS drugs");
        db.execSQL("DROP TABLE IF EXISTS meta");
        onCreate(db);
    }

    // ---------- معلومات ----------
    int count() {
        Cursor c = null;
        try {
            c = getReadableDatabase().rawQuery("SELECT count(*) FROM drugs", null);
            return c.moveToFirst() ? c.getInt(0) : 0;
        } catch (Throwable e) {
            return 0;
        } finally {
            if (c != null) c.close();
        }
    }

    String meta(String k) {
        Cursor c = null;
        try {
            c = getReadableDatabase().rawQuery("SELECT v FROM meta WHERE k=?", new String[]{k});
            return c.moveToFirst() ? (c.getString(0) == null ? "" : c.getString(0)) : "";
        } catch (Throwable e) {
            return "";
        } finally {
            if (c != null) c.close();
        }
    }

    void setMeta(String k, String v) {
        try {
            ContentValues cv = new ContentValues();
            cv.put("k", k);
            cv.put("v", v);
            getWritableDatabase().insertWithOnConflict("meta", null, cv, SQLiteDatabase.CONFLICT_REPLACE);
        } catch (Throwable ignored) {
        }
    }

    boolean ready() {
        return count() > 100;
    }

    // ---------- الاستيراد ----------

    /** يستورد من الأصل المدمج في التطبيق (أول تشغيل). */
    Result importBundled(Context ctx, Progress p) {
        Result r = new Result();
        try {
            java.io.InputStream in = ctx.getAssets().open("drugs.csv.gz");
            r = importStream(new InputStreamReader(new GZIPInputStream(in, 1 << 16), "UTF-8"), p);
        } catch (Throwable e) {
            r.error = e.getClass().getSimpleName() + ": " + e.getMessage();
        }
        if (r.ok()) clearRecents(ctx);
        return r;
    }

    /** مفاتيح الصفوف بتتغير مع كل استيراد، فقائمة «آخر أدوية» القديمة مبتنفعش. */
    private static void clearRecents(Context ctx) {
        try {
            ctx.getSharedPreferences("nafez", Context.MODE_PRIVATE).edit().remove("drug_recent").apply();
        } catch (Throwable ignored) {
        }
    }

    /** يستورد من ملف نزّلناه (تحديث السيرفر). */
    Result importFile(File f, Progress p) {
        Result r = new Result();
        try {
            // بنبص على أول بايتين مش على امتداد الاسم: السيرفر ساعات بيسمّي الملف .gz
            // وهو في الحقيقة CSV عادي (أو العكس)، والامتداد لوحده بيخلّي الاستيراد يفشل
            Reader rd;
            java.io.BufferedInputStream bin = new java.io.BufferedInputStream(new FileInputStream(f), 1 << 16);
            bin.mark(2);
            int b1 = bin.read(), b2 = bin.read();
            bin.reset();
            if (b1 == 0x1f && b2 == 0x8b) {
                rd = new InputStreamReader(new GZIPInputStream(bin, 1 << 16), "UTF-8");
            } else {
                rd = new InputStreamReader(bin, "UTF-8");
            }
            r = importStream(rd, p);
        } catch (Throwable e) {
            r.error = e.getClass().getSimpleName() + ": " + e.getMessage();
        }
        return r;
    }

    private Result importStream(Reader rd, final Progress p) throws Exception {
        final Result res = new Result();
        long t0 = System.currentTimeMillis();
        SQLiteDatabase db = getWritableDatabase();
        db.beginTransaction();
        SQLiteStatement st = null;
        try {
            db.execSQL("DROP TABLE IF EXISTS drugs_new");
            db.execSQL("CREATE TABLE drugs_new(" + COLS_DDL + ")");
            st = db.compileStatement("INSERT OR REPLACE INTO drugs_new VALUES " +
                    "(?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)");
            final SQLiteStatement ins = st;
            final String[] header = {null};
            final int[][] map = {null};
            final int[] done = {0};
            final long[] lastTick = {0};
            final String[] vals = new String[20];
            Csv.parse(rd, new Csv.Row() {
                public void row(String[] f) {
                    if (header[0] == null) {
                        StringBuilder sb = new StringBuilder();
                        for (int i = 0; i < f.length; i++) {
                            String h = f[i];
                            if (i == 0 && h.length() > 0 && h.charAt(0) == '\uFEFF') h = h.substring(1);
                            if (i > 0) sb.append(',');
                            sb.append(h.trim());
                        }
                        header[0] = sb.toString();
                        String[] hs = header[0].split(",", -1);
                        int[] m = new int[COLS_ARRAY.length];
                        for (int i = 0; i < m.length; i++) m[i] = -1;
                        for (int i = 0; i < hs.length; i++) {
                            for (int c = 0; c < COLS_ARRAY.length; c++) {
                                if (COLS_ARRAY[c].equals(hs[i])) { m[c] = i; break; }
                            }
                        }
                        map[0] = m;
                        return;
                    }
                    int[] m = map[0];
                    if (m == null) return;
                    for (int c = 0; c < m.length; c++) {
                        int at = m[c];
                        vals[c] = (at >= 0 && at < f.length) ? f[at] : null;
                    }
                    // مفتاح الصف = رقم الصف نفسه (مضمون إنه فريد)،
                    // وid الأصلي من الملف بيتحفظ في src_id لأنه مش فريد (فيه تكرار في الملف)
                    ins.clearBindings();
                    ins.bindLong(1, done[0] + 1);
                    for (int c = 1; c < m.length; c++) {
                        String v = vals[c];
                        if (v == null) ins.bindNull(c + 1);
                        else ins.bindString(c + 1, v);
                    }
                    String srcId = vals[0];
                    if (srcId == null) ins.bindNull(21); else ins.bindString(21, srcId);
                    ins.executeInsert();
                    done[0]++;
                    long now = System.currentTimeMillis();
                    if (p != null && now - lastTick[0] > 300) {
                        lastTick[0] = now;
                        p.progress(done[0], 0, "import");
                    }
                }
            });
            if (done[0] < 100) throw new IllegalStateException("الملف فيه " + done[0] + " صف بس");
            db.execSQL("DROP TABLE IF EXISTS drugs");
            db.execSQL("ALTER TABLE drugs_new RENAME TO drugs");
            db.execSQL("CREATE INDEX IF NOT EXISTS idx_drugs_barcode ON drugs(barcode)");
            db.execSQL("CREATE INDEX IF NOT EXISTS idx_drugs_name ON drugs(name)");
            String src = "", date = "";
            Cursor c = db.rawQuery("SELECT source, source_date FROM drugs LIMIT 1", null);
            if (c.moveToFirst()) { src = c.getString(0) == null ? "" : c.getString(0); date = c.getString(1) == null ? "" : c.getString(1); }
            c.close();
            putMeta(db, "rows", "" + done[0]);
            putMeta(db, "imported_at", "" + System.currentTimeMillis());
            putMeta(db, "source", src);
            putMeta(db, "source_date", date);
            db.setTransactionSuccessful();
            res.rows = done[0];
            res.source = src;
            res.date = date;
        } catch (Throwable e) {
            res.error = e.getClass().getSimpleName() + ": " + e.getMessage();
            try { db.execSQL("DROP TABLE IF EXISTS drugs_new"); } catch (Throwable ignored) { }
        } finally {
            if (st != null) { try { st.close(); } catch (Throwable ignored) { } }
            db.endTransaction();
            res.ms = System.currentTimeMillis() - t0;
        }
        return res;
    }

    private static void putMeta(SQLiteDatabase db, String k, String v) {
        ContentValues cv = new ContentValues();
        cv.put("k", k);
        cv.put("v", v);
        db.insertWithOnConflict("meta", null, cv, SQLiteDatabase.CONFLICT_REPLACE);
    }

    // ---------- قراءة ----------

    /** يبني فهرس البحث في الرام من القاعدة. */
    void fillIndex(DrugIndex idx, Progress p) {
        idx.clear();
        Cursor c = null;
        try {
            c = getReadableDatabase().rawQuery(
                    "SELECT id, name, arabic, active, company, price FROM drugs ORDER BY id", null);
            int i = 0;
            while (c.moveToNext()) {
                idx.add(c.getInt(0), c.getString(1), c.getString(2), c.getString(3), c.getString(4), c.getString(5));
                i++;
                if (p != null && (i & 2047) == 0) p.progress(i, 0, "index");
            }
        } finally {
            if (c != null) c.close();
        }
    }

    static final class Drug {
        int id;
        String name = "", arabic = "", active = "", company = "", price = "", oldprice = "",
                barcode = "", units = "", description = "", uses = "", image = "", priceSource = "",
                source = "", sourceDate = "", dwaUrl = "";
        String title() { return arabic.length() > 0 ? arabic : name; }
    }

    Drug byId(int id) {
        Cursor c = null;
        try {
            c = getReadableDatabase().rawQuery("SELECT id,name,arabic,active,company,price,oldprice,barcode,units,description,uses,image,price_source,source,source_date,dwa_url FROM drugs WHERE id=? LIMIT 1",
                    new String[]{"" + id});
            return c.moveToFirst() ? read(c) : null;
        } catch (Throwable e) {
            return null;
        } finally {
            if (c != null) c.close();
        }
    }

    Drug byBarcode(String code) {
        if (code == null) return null;
        String t = code.trim();
        if (t.length() == 0) return null;
        String[] tries = {t, strip0(t), pad14(t), strip0(pad14(t))};
        Cursor c = null;
        try {
            for (int i = 0; i < tries.length; i++) {
                if (tries[i] == null || tries[i].length() == 0) continue;
                c = getReadableDatabase().rawQuery(
                        "SELECT id,name,arabic,active,company,price,oldprice,barcode,units,description,uses,image,price_source,source,source_date,dwa_url FROM drugs WHERE barcode=? LIMIT 1",
                        new String[]{tries[i]});
                if (c.moveToFirst()) { Drug d = read(c); c.close(); return d; }
                c.close();
                c = null;
            }
            return null;
        } catch (Throwable e) {
            return null;
        } finally {
            if (c != null) c.close();
        }
    }

    private static String strip0(String t) {
        int i = 0;
        while (i < t.length() - 1 && t.charAt(i) == '0') i++;
        return t.substring(i);
    }

    private static String pad14(String t) {
        StringBuilder sb = new StringBuilder(t);
        while (sb.length() < 14) sb.insert(0, '0');
        return sb.toString();
    }

    /** بحث في الاستخدام/الوصف بالنص (مسار تاني لما الاسم ميجيبش نتائج). */
    int[] byUses(String token, int limit) {
        if (token == null || token.length() < 3) return new int[0];
        Cursor c = null;
        try {
            c = getReadableDatabase().rawQuery(
                    "SELECT id FROM drugs WHERE uses LIKE ? OR description LIKE ? LIMIT " + Math.max(1, limit),
                    new String[]{"%" + token + "%", "%" + token + "%"});
            int[] out = new int[c.getCount()];
            int i = 0;
            while (c.moveToNext()) out[i++] = c.getInt(0);
            return out;
        } catch (Throwable e) {
            return new int[0];
        } finally {
            if (c != null) c.close();
        }
    }

    private static Drug read(Cursor c) {
        Drug d = new Drug();
        d.id = c.getInt(0);
        d.name = s(c, 1); d.arabic = s(c, 2); d.active = s(c, 3); d.company = s(c, 4);
        d.price = s(c, 5); d.oldprice = s(c, 6); d.barcode = s(c, 7); d.units = s(c, 8);
        d.description = s(c, 9); d.uses = s(c, 10); d.image = s(c, 11); d.priceSource = s(c, 12);
        d.source = s(c, 13); d.sourceDate = s(c, 14); d.dwaUrl = s(c, 15);
        return d;
    }

    private static String s(Cursor c, int i) {
        try {
            String v = c.getString(i);
            return v == null ? "" : v;
        } catch (Throwable e) {
            return "";
        }
    }
}
