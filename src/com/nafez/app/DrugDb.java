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
    static final int VER = 3;   // 2: مفتاح الصف بقى رقم الصف، وid الأصلي في src_id

    static final String COLS = "id,name,arabic,active,company,price,oldprice,barcode,barcode_valid,slug,units,description,uses,image,price_source,image_source,source,source_date,dwa_id,dwa_url,price_date,price_prev,price_prev_date,price_candidates,price_disagree,price_confidence,category,strength,form,pack,sources_all,n_sources,review,source_ids";
    static final String[] COLS_ARRAY = COLS.split(",");
    static final String COLS_DDL =
            "id INTEGER PRIMARY KEY, name TEXT, arabic TEXT, active TEXT, company TEXT, price TEXT, " +
            "oldprice TEXT, barcode TEXT, barcode_valid TEXT, slug TEXT, units TEXT, description TEXT, " +
            "uses TEXT, image TEXT, price_source TEXT, image_source TEXT, source TEXT, source_date TEXT, " +
            "dwa_id TEXT, dwa_url TEXT, price_date TEXT, price_prev TEXT, price_prev_date TEXT, price_candidates TEXT, " +
            "price_disagree TEXT, price_confidence TEXT, category TEXT, strength TEXT, form TEXT, pack TEXT, " +
            "sources_all TEXT, n_sources TEXT, review TEXT, source_ids TEXT, src_id TEXT";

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
            // الأعمدة بتتقرا من الجدول نفسه (PRAGMA) مش من الملف: أي عمود يتضاف
            // بعدين مايكسرش الاستيراد، ومفيش عدّ بالإيد يتغلط.
            java.util.ArrayList<String> tcols = new java.util.ArrayList<String>();
            Cursor tc = db.rawQuery("PRAGMA table_info(drugs_new)", null);
            while (tc.moveToNext()) tcols.add(tc.getString(1));
            tc.close();
            final String[] tcol = tcols.toArray(new String[0]);
            if (tcol.length < 3) throw new IllegalStateException("الجدول الجديد مالوش أعمدة");
            StringBuilder q = new StringBuilder("INSERT OR REPLACE INTO drugs_new(");
            for (int i = 0; i < tcol.length; i++) { if (i > 0) q.append(','); q.append(tcol[i]); }
            q.append(") VALUES (");
            for (int i = 0; i < tcol.length; i++) { if (i > 0) q.append(','); q.append('?'); }
            q.append(')');
            st = db.compileStatement(q.toString());
            final SQLiteStatement ins = st;
            final String[] header = {null};
            final boolean[] badHeader = {false};
            final int[] hdrLen = {0};
            final int[] srcColAt = {-1};
            final int[] hdrAt = new int[tcol.length];
            for (int i = 0; i < hdrAt.length; i++) hdrAt[i] = -1;
            final int[] done = {0};
            final int[] badWidth = {-1};
            final long[] lastTick = {0};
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
                        hdrLen[0] = hs.length;
                        for (int i = 0; i < hs.length; i++) {
                            if ("id".equals(hs[i]) && srcColAt[0] < 0) srcColAt[0] = i;
                            for (int c = 0; c < tcol.length; c++) {
                                if (tcol[c].equals(hs[i])) { hdrAt[c] = i; break; }
                            }
                        }
                        int needName = -1, needAr = -1;
                        for (int c = 0; c < tcol.length; c++) {
                            if (tcol[c].equals("name")) needName = hdrAt[c];
                            if (tcol[c].equals("arabic")) needAr = hdrAt[c];
                        }
                        if (needName < 0 && needAr < 0) badHeader[0] = true;
                        return;
                    }
                    if (f.length != hdrLen[0] && badWidth[0] < 0) badWidth[0] = f.length;
                    // مفتاح الصف = رقم الصف نفسه (مضمون إنه فريد)، وid الأصلي في src_id
                    ins.clearBindings();
                    for (int c = 0; c < tcol.length; c++) {
                        String name = tcol[c];
                        int at = hdrAt[c];
                        if ("id".equals(name)) { ins.bindLong(c + 1, done[0] + 1); continue; }
                        if ("src_id".equals(name)) at = srcColAt[0];
                        String v = (at >= 0 && at < f.length) ? f[at] : null;
                        if (v == null) ins.bindNull(c + 1); else ins.bindString(c + 1, v);
                    }
                    ins.executeInsert();
                    done[0]++;
                    long now = System.currentTimeMillis();
                    if (p != null && now - lastTick[0] > 300) {
                        lastTick[0] = now;
                        p.progress(done[0], 0, "import");
                    }
                }
            });
            if (badWidth[0] >= 0) {
                throw new IllegalStateException("صفوف بعدد أعمدة مختلف: الهيدر " + hdrLen[0]
                        + " عمود وفي صف " + badWidth[0] + " عمود — الملف مش سليم");
            }
            if (badHeader[0]) throw new IllegalStateException("الملف الجديد مش فيه عمود الاسم — مش بنستبدل");
            if (done[0] < 100) throw new IllegalStateException("الملف فيه " + done[0] + " صف بس");
            // حماية من ملف ناقص: لو الجديد أقل من نص اللي عندنا، مانستبدلش
            int prevRows = 0;
            try {
                Cursor mc = db.rawQuery("SELECT v FROM meta WHERE k='rows'", null);
                if (mc.moveToFirst() && mc.getString(0) != null) prevRows = Integer.parseInt(mc.getString(0).trim());
                mc.close();
            } catch (Throwable ig) { }
            if (prevRows > 0 && done[0] < prevRows / 2) {
                throw new IllegalStateException("الملف الجديد فيه " + done[0] + " صف مقابل " + prevRows
                        + " عندنا — شكله ناقص، مش هنستبدل");
            }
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
                    "SELECT id, name, arabic, active, company, price, price_date FROM drugs ORDER BY id", null);
            int i = 0;
            while (c.moveToNext()) {
                idx.add(c.getInt(0), c.getString(1), c.getString(2), c.getString(3), c.getString(4), priceLabel(c.getString(5), c.getString(6)));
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
        String priceDate = "", priceCandidates = "", priceDisagree = "", priceConfidence = "", category = "";
        String title() { return arabic.length() > 0 ? arabic : name; }

        /** السعر للعرض: «19 ج.م» أو «سعر غير مؤكد» أو «السعر غير متاح». */
        String priceText() { return priceLabel(price, priceDate); }

        boolean disagree() {
            String v = priceDisagree == null ? "" : priceDisagree.trim();
            return v.equals("1") || v.equalsIgnoreCase("true") || v.equalsIgnoreCase("yes");
        }

        /** الأسعار المختلفة بالمصدر والتاريخ — لما المصادر تختلف. */
        String priceAlt() {
            if (!disagree() || priceCandidates == null || priceCandidates.trim().length() == 0) return "";
            StringBuilder sb = new StringBuilder();
            try {
                org.json.JSONArray arr = new org.json.JSONArray(priceCandidates);
                int shown = 0;
                for (int i = 0; i < arr.length() && shown < 4; i++) {
                    org.json.JSONObject o = arr.optJSONObject(i);
                    if (o == null) continue;
                    String src = o.optString("source", "");
                    double pr = o.optDouble("price", -1);
                    String dt = o.optString("date", "");
                    if (src.length() == 0 || pr < 0) continue;
                    if (sb.length() > 0) sb.append(" · ");
                    sb.append(src).append(' ').append(fmt(pr));
                    sb.append(dt.length() > 0 ? " (" + dt + ")" : " (بدون تاريخ)");
                    shown++;
                }
            } catch (Throwable e) {
                return "";
            }
            return sb.toString();
        }

        private static String fmt(double v) {
            if (Math.abs(v - Math.round(v)) < 0.01) return Math.round(v) + " ج.م";
            return String.format(java.util.Locale.US, "%.2f", v) + " ج.م";
        }
    }

    Drug byId(int id) {
        Cursor c = null;
        try {
            c = getReadableDatabase().rawQuery("SELECT id,name,arabic,active,company,price,oldprice,barcode,units,description,uses,image,price_source,source,source_date,dwa_url,price_date,price_candidates,price_disagree,price_confidence,category FROM drugs WHERE id=? LIMIT 1",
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
                        "SELECT id,name,arabic,active,company,price,oldprice,barcode,units,description,uses,image,price_source,source,source_date,dwa_url,price_date,price_candidates,price_disagree,price_confidence,category FROM drugs WHERE barcode=? LIMIT 1",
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
        d.priceDate = s(c, 16); d.priceCandidates = s(c, 17); d.priceDisagree = s(c, 18);
        d.priceConfidence = s(c, 19); d.category = s(c, 20);
        return d;
    }

    /** نص السعر الموحّد اللي بيتعرض في كل الشاشات. */
    static String priceLabel(String price, String date) {
        String p = price == null ? "" : price.trim();
        if (p.length() == 0 || p.equals("0") || p.equals("0.0")) return "السعر غير متاح";
        String d = date == null ? "" : date.trim();
        if (d.length() == 0) return "سعر غير مؤكد";
        return p + " ج.م";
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
