package com.nafez.app;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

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
    static final int VER = 1;

    static final String COLS = "id,name,arabic,active,company,price,oldprice,barcode,barcode_valid,slug,units,description,uses,image,price_source,image_source,source,source_date,dwa_id,dwa_url";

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
        db.execSQL("CREATE TABLE drugs(" +
                "id INTEGER PRIMARY KEY, name TEXT, arabic TEXT, active TEXT, company TEXT, price TEXT, " +
                "oldprice TEXT, barcode TEXT, barcode_valid TEXT, slug TEXT, units TEXT, description TEXT, " +
                "uses TEXT, image TEXT, price_source TEXT, image_source TEXT, source TEXT, source_date TEXT, " +
                "dwa_id TEXT, dwa_url TEXT)");
        db.execSQL("CREATE TABLE meta(k TEXT PRIMARY KEY, v TEXT)");
        db.execSQL("CREATE INDEX idx_drugs_barcode ON drugs(barcode)");
        db.execSQL("CREATE INDEX idx_drugs_name ON drugs(name)");
    }

    public void onUpgrade(SQLiteDatabase db, int oldV, int newV) {
        // النسخة الأولى: مفيش ترقية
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
        return r;
    }

    /** يستورد من ملف نزّلناه (تحديث السيرفر). */
    Result importFile(File f, Progress p) {
        Result r = new Result();
        try {
            Reader rd;
            if (f.getName().endsWith(".gz")) rd = new InputStreamReader(new GZIPInputStream(new FileInputStream(f), 1 << 16), "UTF-8");
            else rd = new InputStreamReader(new FileInputStream(f), "UTF-8");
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
        try {
            db.execSQL("DROP TABLE IF EXISTS drugs_new");
            db.execSQL("CREATE TABLE drugs_new(" +
                    "id INTEGER PRIMARY KEY, name TEXT, arabic TEXT, active TEXT, company TEXT, price TEXT, " +
                    "oldprice TEXT, barcode TEXT, barcode_valid TEXT, slug TEXT, units TEXT, description TEXT, " +
                    "uses TEXT, image TEXT, price_source TEXT, image_source TEXT, source TEXT, source_date TEXT, " +
                    "dwa_id TEXT, dwa_url TEXT)");
            final String[] header = {null};
            final int[] done = {0};
            final long[] lastTick = {0};
            ContentValues cv = new ContentValues();
            final SQLiteDatabase fdb = db;
            final ContentValues fcv = cv;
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
                        return;
                    }
                    String[] h = header[0].split(",", -1);
                    fcv.clear();
                    int id = 0;
                    for (int i = 0; i < h.length && i < f.length; i++) {
                        String k = h[i];
                        String v = f[i];
                        if ("id".equals(k)) {
                            try { id = Integer.parseInt(v.trim()); } catch (Exception e) { id = done[0] + 1; }
                            fcv.put("id", id);
                        } else if ("name".equals(k)) fcv.put("name", v);
                        else if ("arabic".equals(k)) fcv.put("arabic", v);
                        else if ("active".equals(k)) fcv.put("active", v);
                        else if ("company".equals(k)) fcv.put("company", v);
                        else if ("price".equals(k)) fcv.put("price", v);
                        else if ("oldprice".equals(k)) fcv.put("oldprice", v);
                        else if ("barcode".equals(k)) fcv.put("barcode", v);
                        else if ("barcode_valid".equals(k)) fcv.put("barcode_valid", v);
                        else if ("slug".equals(k)) fcv.put("slug", v);
                        else if ("units".equals(k)) fcv.put("units", v);
                        else if ("description".equals(k)) fcv.put("description", v);
                        else if ("uses".equals(k)) fcv.put("uses", v);
                        else if ("image".equals(k)) fcv.put("image", v);
                        else if ("price_source".equals(k)) fcv.put("price_source", v);
                        else if ("image_source".equals(k)) fcv.put("image_source", v);
                        else if ("source".equals(k)) fcv.put("source", v);
                        else if ("source_date".equals(k)) fcv.put("source_date", v);
                        else if ("dwa_id".equals(k)) fcv.put("dwa_id", v);
                        else if ("dwa_url".equals(k)) fcv.put("dwa_url", v);
                    }
                    if (id <= 0) return;
                    fdb.insertWithOnConflict("drugs_new", null, fcv, SQLiteDatabase.CONFLICT_REPLACE);
                    done[0]++;
                    long now = System.currentTimeMillis();
                    if (p != null && now - lastTick[0] > 250) {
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
            ContentValues m1 = new ContentValues(); m1.put("k", "rows"); m1.put("v", "" + done[0]);
            db.insertWithOnConflict("meta", null, m1, SQLiteDatabase.CONFLICT_REPLACE);
            ContentValues m2 = new ContentValues(); m2.put("k", "imported_at"); m2.put("v", "" + System.currentTimeMillis());
            db.insertWithOnConflict("meta", null, m2, SQLiteDatabase.CONFLICT_REPLACE);
            ContentValues m3 = new ContentValues(); m3.put("k", "source"); m3.put("v", src);
            db.insertWithOnConflict("meta", null, m3, SQLiteDatabase.CONFLICT_REPLACE);
            ContentValues m4 = new ContentValues(); m4.put("k", "source_date"); m4.put("v", date);
            db.insertWithOnConflict("meta", null, m4, SQLiteDatabase.CONFLICT_REPLACE);
            db.setTransactionSuccessful();
            res.rows = done[0];
            res.source = src;
            res.date = date;
        } catch (Throwable e) {
            res.error = e.getClass().getSimpleName() + ": " + e.getMessage();
            db.execSQL("DROP TABLE IF EXISTS drugs_new");
        } finally {
            db.endTransaction();
            res.ms = System.currentTimeMillis() - t0;
        }
        return res;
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
