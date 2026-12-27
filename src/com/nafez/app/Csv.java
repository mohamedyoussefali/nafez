package com.nafez.app;

import java.io.IOException;
import java.io.Reader;

/** قارئ CSV بسيط (RFC 4180): علامات تنصيص، فاصلة جوه النص، سطور جوه النص. */
final class Csv {

    interface Row { void row(String[] fields); }

    private Csv() {}

    static void parse(Reader in, Row cb) throws IOException {
        StringBuilder field = new StringBuilder(64);
        String[] fields = new String[24];
        int nf = 0;
        boolean quoted = false;
        boolean any = false;
        int c;
        int pending = -1;   // حرف اتقرا زيادة (لما السطر بينتهي بـCR لوحده)
        while (true) {
            if (pending != -1) { c = pending; pending = -1; }
            else c = in.read();
            if (c == -1) break;
            char ch = (char) c;
            if (quoted) {
                if (ch == '"') {
                    int next = in.read();
                    if (next == '"') { field.append('"'); }
                    else {
                        quoted = false;
                        if (next != -1) {
                            if (next == ',') {
                                if (nf == fields.length) fields = grow(fields);
                                fields[nf++] = field.toString(); field.setLength(0);
                            } else if (next == '\n' || next == '\r') {
                                if (nf == fields.length) fields = grow(fields);
                                fields[nf++] = field.toString(); field.setLength(0);
                                if (any || nf > 1) cb.row(trim(fields, nf));
                                nf = 0; any = false;
                                if (next == '\r') { int n2 = in.read(); if (n2 != '\n' && n2 != -1) pending = n2; }
                            } else {
                                field.append((char) next);
                            }
                        }
                    }
                } else {
                    field.append(ch);
                }
                any = true;
                continue;
            }
            if (ch == '"' && field.length() == 0) { quoted = true; any = true; continue; }
            if (ch == ',') {
                if (nf == fields.length) fields = grow(fields);
                fields[nf++] = field.toString(); field.setLength(0);
                any = true;
                continue;
            }
            if (ch == '\n' || ch == '\r') {
                if (nf == fields.length) fields = grow(fields);
                fields[nf++] = field.toString(); field.setLength(0);
                if (any || nf > 1) cb.row(trim(fields, nf));
                nf = 0; any = false;
                if (ch == '\r') {
                    int n2 = in.read();
                    if (n2 != '\n' && n2 != -1) pending = n2;   // سطر جديد من نوع CR بس
                }
                continue;
            }
            field.append(ch);
            any = true;
        }
        if (nf > 0 || field.length() > 0) {
            if (nf == fields.length) fields = grow(fields);
            fields[nf++] = field.toString();
            cb.row(trim(fields, nf));
        }
    }

    private static String[] grow(String[] a) {
        String[] b = new String[a.length + 8];
        System.arraycopy(a, 0, b, 0, a.length);
        return b;
    }

    private static String[] trim(String[] f, int n) {
        String[] out = new String[n];
        System.arraycopy(f, 0, out, 0, n);
        return out;
    }
}
