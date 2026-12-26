package nafez;

import javafx.animation.PauseTransition;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.concurrent.Worker;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.*;
import javafx.scene.paint.Color;
import javafx.scene.text.Font;
import javafx.scene.text.Text;
import javafx.scene.web.WebEngine;
import javafx.scene.web.WebView;
import javafx.stage.Stage;

import nafez.NafezIndex;
import javafx.util.Duration;

import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** نفذ — desktop, pure JavaFX. Same palette, same data, same version as the APK. */
public class Desktop extends Application {

    // ===================== THEME =====================
    static final String ACC = "#D0473E", ACC_DARK = "#C2381F", BG = "#F7F7F7", SURF = "#FFFFFF";
    static final String INK = "#111111", MUT = "#444444", LINE = "#EBEBEB", GREEN = "#148524";
    static final double SPLASH_MS = 3200;

    static Font almarai;

    Stage stage;
    StackPane root;
    BorderPane main;
    VBox content;
    NafezIndex.Index idx = null;
    boolean onHome = true;
    int openCat = -1;
    String catStore = "";
    TextField search;
    HBox storeRow;
    Label banner;
    List<Map<String, Object>> sources = new ArrayList<>();
    List<Map<String, Object>> embedded = new ArrayList<>();
    Map<String, Object> currentSource;
    Map<String, Object> currentTree;
    List<Map<String, Object>> lastItems = new ArrayList<>();
    String lastTitle = "";

    static String shotPath = null;
    static long shotDelay = 0;
    static String srcIdArg = null;
    static String searchArg = null;
    static int catArg = -1;
    static boolean openFirst = false;
    static String openSiteUrl = null;
    static boolean openSupport = false;

    @Override
    public void start(Stage st) {
        stage = st;
        if (shotPath != null) {
            PauseTransition sp2 = new PauseTransition(Duration.millis(shotDelay));
            sp2.setOnFinished(e -> { snapshot(shotPath); Platform.exit(); });
            sp2.play();
        }
        almarai = loadFont();
        root = new StackPane();
        root.setNodeOrientation(javafx.geometry.NodeOrientation.RIGHT_TO_LEFT);
        Scene sc = new Scene(root, 1180, 820);
        stage.setScene(sc);
        stage.setTitle("نفذ — نسخة الكمبيوتر " + BuildInfo.NAME);
        stage.show();
        root.getChildren().add(splash());
        PauseTransition p = new PauseTransition(Duration.millis(SPLASH_MS));
        p.setOnFinished(e -> {
            root.getChildren().setAll(mainPane());
            root.getChildren().add(supportFab());
            if (openSupport) {
                PauseTransition ps = new PauseTransition(Duration.millis(900));
                ps.setOnFinished(ev -> supportPopup());
                ps.play();
            }
            loadSources();
            checkVersion();
            if (openSiteUrl != null) {
                PauseTransition sp3 = new PauseTransition(Duration.millis(2500));
                sp3.setOnFinished(x -> openSite(openSiteUrl, "الموقع"));
                sp3.play();
            } else if (openFirst && currentTree != null) {
                PauseTransition sp3 = new PauseTransition(Duration.millis(1500));
                sp3.setOnFinished(x -> {
                    List<Object> secs = (List<Object>) currentTree.get("sections");
                    if (!secs.isEmpty()) openSection((Map<String, Object>) secs.get(0));
                });
                sp3.play();
            }
        });
        p.play();
    }

    void snapshot(String path) {
        try {
            javafx.scene.image.WritableImage img = root.snapshot(null, null);
            int w = (int) img.getWidth(), h = (int) img.getHeight();
            java.awt.image.BufferedImage bi = new java.awt.image.BufferedImage(w, h, java.awt.image.BufferedImage.TYPE_INT_ARGB);
            javafx.scene.image.PixelReader pr = img.getPixelReader();
            for (int y = 0; y < h; y++)
                for (int x = 0; x < w; x++)
                    bi.setRGB(x, y, pr.getArgb(x, y));
            javax.imageio.ImageIO.write(bi, "png", new java.io.File(path));
            System.out.println("SHOT=" + path);
        } catch (Throwable t) {
            t.printStackTrace();
        }
    }

    static Font loadFont() {
        try {
            InputStream in = Desktop.class.getResourceAsStream("/assets/fonts/Almarai-ExtraBold.ttf");
            return Font.loadFont(in, 14);
        } catch (Throwable e) {
            return Font.font("SansSerif", 14);
        }
    }

    static Font ar(double size) {
        return almarai == null ? Font.font("SansSerif", size) : Font.font(almarai.getFamily(), size);
    }

    // ---------- splash ----------
    Pane splash() {
        Pane p = new Pane();
        p.setBackground(new Background(new BackgroundFill(Color.web(ACC), CornerRadii.EMPTY, Insets.EMPTY)));
        Text n = new Text("N");
        n.setFill(Color.WHITE);
        n.setFont(Font.font("SansSerif", 190));
        Text w = new Text("نفذ");
        w.setFill(Color.WHITE);
        w.setFont(ar(64));
        Text v = new Text("الإصدار " + BuildInfo.NAME);
        v.setFill(Color.web("#F7F7F7"));
        v.setFont(Font.font("SansSerif", 15));
        p.getChildren().addAll(n, w, v);
        p.widthProperty().addListener((o, a, b) -> layoutSplash(p, n, w, v));
        p.heightProperty().addListener((o, a, b) -> layoutSplash(p, n, w, v));
        return p;
    }

    void layoutSplash(Pane p, Text n, Text w, Text v) {
        double cx = p.getWidth() / 2, cy = p.getHeight() / 2;
        n.applyCss();
        w.applyCss();
        v.applyCss();
        n.relocate(cx - n.getLayoutBounds().getWidth() / 2, cy - 220);
        w.relocate(cx - w.getLayoutBounds().getWidth() / 2, cy + 10);
        v.relocate(cx - v.getLayoutBounds().getWidth() / 2, cy + 95);
    }

    // ---------- main shell ----------
    BorderPane mainPane() {
        main = new BorderPane();
        main.setBackground(new Background(new BackgroundFill(Color.web(BG), CornerRadii.EMPTY, Insets.EMPTY)));

        VBox header = new VBox(10);
        header.setPadding(new Insets(14, 22, 16, 22));
        header.setBackground(new Background(new BackgroundFill(Color.web(ACC), CornerRadii.EMPTY, Insets.EMPTY)));

        HBox top = new HBox(10);
        top.setAlignment(Pos.CENTER_RIGHT);
        Button menu = new Button("\u2630");
        menu.setStyle("-fx-background-color: transparent; -fx-text-fill: white; -fx-font-size: 20px; -fx-cursor: hand;");
        menu.setOnAction(e -> openMenu(menu));
        Text n = new Text("N");
        n.setFill(Color.WHITE);
        n.setFont(Font.font("SansSerif", 30));
        Label word = new Label("نفذ");
        word.setFont(ar(30));
        word.setTextFill(Color.WHITE);
        Label tag = new Label("تكنولوجيا • لابتوب • موبايل");
        tag.setFont(Font.font("SansSerif", 12));
        tag.setTextFill(Color.web("#F7F7F7"));
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        storeRow = new HBox(8);
        storeRow.setAlignment(Pos.CENTER_LEFT);
        top.getChildren().addAll(menu, n, word, tag, spacer, storeRow);

        search = new TextField();
        search.setPromptText("ما الذي تبحث عنه؟");
        search.setFont(Font.font("SansSerif", 14));
        search.setStyle("-fx-background-radius: 20; -fx-padding: 9 14 9 14; -fx-background-color: white;");
        search.setOnAction(e -> {
            String q = search.getText().trim();
            if (!q.isEmpty()) searchIndex(q);
        });

        header.getChildren().addAll(top, search);
        main.setTop(header);

        banner = new Label("");
        banner.setMaxWidth(Double.MAX_VALUE);
        banner.setStyle("-fx-background-color: #FFF3CD; -fx-padding: 8 12 8 12;");
        banner.setVisible(false);
        banner.setManaged(false);

        content = new VBox(14);
        content.setPadding(new Insets(16, 22, 16, 22));
        ScrollPane sc = new ScrollPane(content);
        sc.setFitToWidth(true);
        sc.setStyle("-fx-background: " + BG + "; -fx-background-color: " + BG + ";");
        VBox center = new VBox(banner, sc);
        VBox.setVgrow(sc, Priority.ALWAYS);
        main.setCenter(center);

        HBox bottom = new HBox(28);
        bottom.setAlignment(Pos.CENTER);
        bottom.setPadding(new Insets(10));
        bottom.setBackground(new Background(new BackgroundFill(Color.web(SURF), CornerRadii.EMPTY, Insets.EMPTY)));
        bottom.setStyle("-fx-border-color: " + LINE + "; -fx-border-width: 1 0 0 0;");
        for (String t : new String[]{"الرئيسية", "المتاجر", "الفئات", "ما الجديد"}) {
            Label l = new Label(t);
            l.setFont(Font.font("SansSerif", 13));
            l.setTextFill(Color.web(t.equals("الرئيسية") ? ACC : MUT));
            bottom.getChildren().add(l);
        }
        main.setBottom(bottom);
        return main;
    }

    void openMenu(Button anchor) {
        ContextMenu m = new ContextMenu();
        MenuItem home = new MenuItem("الرئيسية — الأقسام");
        home.setOnAction(e -> showSections());
        m.getItems().add(home);
        m.getItems().add(new SeparatorMenuItem());
        for (Map<String, Object> s : sources) {
            MenuItem it = new MenuItem("المتجر: " + s.get("name"));
            it.setOnAction(e -> selectSource(s));
            m.getItems().add(it);
        }
        if (!embedded.isEmpty()) {
            m.getItems().add(new SeparatorMenuItem());
            MenuItem head = new MenuItem("مواقع مدمجة (بتفتح جوه التطبيق)");
            head.setDisable(true);
            m.getItems().add(head);
            Map<String, Menu> groups = new LinkedHashMap<String, Menu>();
            for (Map<String, Object> s : embedded) {
                MenuItem it = new MenuItem(String.valueOf(s.get("name")));
                it.setOnAction(e -> openSite(String.valueOf(s.get("url")), String.valueOf(s.get("name"))));
                Object icon = s.get("icon");
                if (icon != null && !String.valueOf(icon).isEmpty()) {
                    javafx.scene.control.Label badge = new javafx.scene.control.Label(String.valueOf(icon).substring(0, 1));
                    badge.setTextFill(Color.WHITE);
                    badge.setStyle("-fx-background-color: #D0473E; -fx-background-radius: 6; -fx-padding: 1 6 1 6; -fx-font-weight: bold;");
                    it.setGraphic(badge);
                }
                Object grp = s.get("group");
                if (grp != null && !String.valueOf(grp).isEmpty()) {
                    String g = String.valueOf(grp);
                    Menu sub = groups.get(g);
                    if (sub == null) { sub = new Menu(g); groups.put(g, sub); m.getItems().add(sub); }
                    sub.getItems().add(it);
                } else {
                    m.getItems().add(it);
                }
            }
        }
        m.show(anchor, javafx.geometry.Side.BOTTOM, 0, 0);
    }

    // ---------- data ----------
    void loadSources() {
        try {
            Map<String, Object> doc = (Map<String, Object>) Json.parse(readResource("/assets/sources.json"));
            for (Object o : (List<Object>) doc.get("sources")) {
                Map<String, Object> m = (Map<String, Object>) o;
                if ("native".equals(m.get("kind"))) sources.add(m);
                else embedded.add(m);
            }
            storeRow.getChildren().clear();
            for (Map<String, Object> s : sources) {
                Button b = new Button(String.valueOf(s.get("name")));
                b.setFont(Font.font("SansSerif", 13));
                b.setStyle("-fx-background-color: white; -fx-background-radius: 6; -fx-padding: 6 14 6 14; -fx-cursor: hand;");
                b.setOnAction(e -> selectSource(s));
                storeRow.getChildren().add(b);
            }
            buildIndex();
            if (searchArg != null) { search.setPromptText(searchArg); searchIndex(searchArg); return; }
            if (catArg >= 0) { showCategory(catArg); return; }
            Map<String, Object> want = null;
            if (srcIdArg != null) for (Map<String, Object> s : sources) if (srcIdArg.equals(String.valueOf(s.get("id")))) want = s;
            if (want != null) selectSource(want);
            else showHome();
        } catch (Exception e) {
            showMessage("مش قادر يقرا قائمة المتاجر: " + e.getMessage());
        }
    }

    void selectSource(Map<String, Object> s) {
        currentSource = s;
        try {
            currentTree = (Map<String, Object>) Json.parse(readResource("/assets/" + s.get("tree")));
            showSections();
        } catch (Exception e) {
            showMessage("مش قادر يقرا أقسام المتجر: " + e.getMessage());
        }
    }

    // ---------- local index over every data-route store ----------
    static File indexFile() {
        File dir = new File(System.getProperty("user.home"), ".nafez");
        dir.mkdirs();
        return new File(dir, "index.tsv");
    }

    NafezIndex.Index loadIndexFile() {
        File f = indexFile();
        if (!f.isFile() || f.length() < 64) return null;
        if (System.currentTimeMillis() - f.lastModified() > 12L * 3600 * 1000) return null;
        NafezIndex.Index i = new NafezIndex.Index();
        try (BufferedReader r = new BufferedReader(new InputStreamReader(new FileInputStream(f), StandardCharsets.UTF_8))) {
            String line;
            while ((line = r.readLine()) != null) {
                String[] q = line.split("\t", -1);
                if (q.length < 6) continue;
                double price = 0;
                try { price = Double.parseDouble(q[2]); } catch (Exception ignored) {}
                i.add(q[0], q[1], price, q[3], q[4], q[5]);
            }
        } catch (Exception e) {
            return null;
        }
        if (i.size() == 0) return null;
        i.build();
        return i;
    }

    void buildIndex() {
        NafezIndex.Index cached = loadIndexFile();
        if (cached != null) { idx = cached; return; }
        new Thread(() -> {
            NafezIndex.Index i = new NafezIndex.Index();
            StringBuilder dump = new StringBuilder();
            for (Map<String, Object> s : sources) {
                if (!"native".equals(String.valueOf(s.get("kind")))) continue;
                String id = String.valueOf(s.get("id"));
                boolean woo = "woo".equals(String.valueOf(s.get("api")));
                int per = woo ? 100 : 250;
                int pages = woo ? 20 : 12;
                for (int page = 1; page <= pages; page++) {
                    String url = woo
                            ? Feed.base(s) + "/wp-json/wc/store/products?per_page=" + per + "&page=" + page + "&orderby=date&order=desc"
                            : Feed.base(s) + "/products.json?limit=" + per + "&page=" + page;
                    try {
                        String body = Feed.get(url);
                        Object root = Json.parse(body);
                        List<Object> arr = root instanceof List ? (List<Object>) root
                                : (List<Object>) ((Map<String, Object>) root).get("products");
                        if (arr == null || arr.isEmpty()) break;
                        for (Object o : arr) {
                            Map<String, Object> m = (Map<String, Object>) o;
                            if (woo) {
                                double price = 0;
                                Object pr = m.get("prices");
                                if (pr instanceof Map) {
                                    Map<String, Object> pm = (Map<String, Object>) pr;
                                    int mu = pm.get("currency_minor_unit") == null ? 2 : (int) Double.parseDouble(String.valueOf(pm.get("currency_minor_unit")));
                                    double div = Math.pow(10, mu);
                                    if (pm.get("price") != null) price = Double.parseDouble(String.valueOf(pm.get("price"))) / div;
                                }
                                if (!Boolean.TRUE.equals(m.get("is_in_stock"))) price = 0;
                                String img = "";
                                Object imgs = m.get("images");
                                if (imgs instanceof List && !((List<Object>) imgs).isEmpty())
                                    img = String.valueOf(((Map<String, Object>) ((List<Object>) imgs).get(0)).get("src"));
                                String sec = "";
                                Object cats = m.get("categories");
                                if (cats instanceof List && !((List<Object>) cats).isEmpty())
                                    sec = String.valueOf(((Map<String, Object>) ((List<Object>) cats).get(0)).get("name"));
                                i.add(id, String.valueOf(m.get("name")), price, img, String.valueOf(m.get("permalink")), sec);
                                dump.append(id).append('\t').append(cleanRow(String.valueOf(m.get("name")))).append('\t')
                                    .append(price).append('\t').append(cleanRow(img)).append('\t')
                                    .append(cleanRow(String.valueOf(m.get("permalink")))).append('\t').append(cleanRow(sec)).append('\n');
                            } else {
                                double price = 0;
                                Object vars = m.get("variants");
                                if (vars instanceof List && !((List<Object>) vars).isEmpty()) {
                                    Object pp = ((Map<String, Object>) ((List<Object>) vars).get(0)).get("price");
                                    if (pp != null) price = Double.parseDouble(String.valueOf(pp));
                                    Object av = ((Map<String, Object>) ((List<Object>) vars).get(0)).get("available");
                                    if (Boolean.FALSE.equals(av)) price = 0;
                                }
                                String img = "";
                                Object imgs = m.get("images");
                                if (imgs instanceof List && !((List<Object>) imgs).isEmpty())
                                    img = String.valueOf(((Map<String, Object>) ((List<Object>) imgs).get(0)).get("src"));
                                String purl = Feed.base(s) + "/products/" + m.get("handle");
                                i.add(id, String.valueOf(m.get("title")), price, img, purl, String.valueOf(m.get("product_type")));
                                dump.append(id).append('\t').append(cleanRow(String.valueOf(m.get("title")))).append('\t')
                                    .append(price).append('\t').append(cleanRow(img)).append('\t')
                                    .append(cleanRow(purl)).append('\t').append(cleanRow(String.valueOf(m.get("product_type")))).append('\n');
                            }
                        }
                        if (arr.size() < per) break;
                        Thread.sleep(200);
                    } catch (Exception ex) {
                        break;
                    }
                }
            }
            i.build();
            try (Writer w = new OutputStreamWriter(new FileOutputStream(indexFile()), StandardCharsets.UTF_8)) {
                w.write(dump.toString());
            } catch (Exception ignored) {}
            Platform.runLater(() -> {
                idx = i;
                if (onHome) showHome();
            });
        }).start();
    }

    void showHome() {
        onHome = true;
        openCat = -1;
        content.getChildren().clear();
        Label head = new Label("أشتري حسب الفئة");
        head.setFont(ar(19));
        head.setTextFill(Color.web(INK));
        FlowPane cats = new FlowPane(10, 10);
        cats.setPrefWrapLength(1100);
        for (int c = 0; c < NafezIndex.CATS.length; c++) {
            final int cat = c;
            VBox box = new VBox(4);
            box.setPrefWidth(232);
            box.setPadding(new Insets(12, 14, 12, 14));
            box.setBackground(new Background(new BackgroundFill(Color.web(SURF), new CornerRadii(10), Insets.EMPTY)));
            box.setStyle("-fx-border-color: " + LINE + "; -fx-border-radius: 10; -fx-cursor: hand;");
            Label t = new Label(NafezIndex.CATS[c]);
            t.setFont(ar(15));
            t.setTextFill(Color.web(INK));
            int n = idx == null ? 0 : idx.storesInCategory(c).size();
            Label sub = new Label(idx == null ? "بيتجهّز…" : (n + " متجر"));
            sub.setFont(Font.font("SansSerif", 11));
            sub.setTextFill(Color.web(MUT));
            box.getChildren().addAll(t, sub);
            box.setOnMouseClicked(e -> showCategory(cat));
            cats.getChildren().add(box);
        }
        Label storesHead = new Label("المتاجر");
        storesHead.setFont(ar(19));
        storesHead.setTextFill(Color.web(INK));
        storesHead.setPadding(new Insets(10, 0, 0, 0));
        FlowPane chips = new FlowPane(8, 8);
        chips.setPrefWrapLength(1100);
        for (Map<String, Object> s : sources) {
            if (!"native".equals(String.valueOf(s.get("kind")))) continue;
            Button b = new Button(String.valueOf(s.get("name")));
            b.setFont(Font.font("SansSerif", 13));
            b.setStyle("-fx-background-color: white; -fx-background-radius: 8; -fx-padding: 7 14 7 14; -fx-cursor: hand;");
            b.setOnAction(e -> selectSource(s));
            chips.getChildren().add(b);
        }
        content.getChildren().addAll(head, cats, storesHead, chips, webStoresCard());
    }

    VBox webStoresCard() {
        List<String> names = new ArrayList<>();
        for (Map<String, Object> s : embedded) names.add(String.valueOf(s.get("name")));
        VBox card = new VBox(6);
        card.setPadding(new Insets(14, 16, 14, 16));
        card.setBackground(new Background(new BackgroundFill(Color.web("#FFF0F4"), new CornerRadii(10), Insets.EMPTY)));
        card.setStyle("-fx-border-color: " + LINE + "; -fx-border-radius: 10; -fx-cursor: hand;");
        Label t = new Label(names.size() + " متاجر كمان تستاهل تشوفها  ›");
        t.setFont(ar(17));
        t.setTextFill(Color.web(ACC));
        Label sub = new Label(String.join(" · ", names) + " — بتفتح جوه التطبيق زي أي صفحة، بأسعارها وعروضها.");
        sub.setWrapText(true);
        sub.setMaxWidth(1020);
        sub.setFont(Font.font("SansSerif", 12));
        sub.setTextFill(Color.web(MUT));
        card.getChildren().addAll(t, sub);
        card.setOnMouseClicked(e -> {
            StringBuilder sb = new StringBuilder("متاجر بتفتح جوه التطبيق:\n");
            for (Map<String, Object> s : embedded) sb.append("• ").append(s.get("name")).append("\n");
            showMessage(sb.toString());
        });
        return card;
    }

    void showCategory(int cat) {
        onHome = false;
        openCat = cat;
        if (idx == null) { showMessage("فهرس البحث لسه بيتجهّز… جرّب بعد شوية"); return; }
        List<Map<String, Object>> items = new ArrayList<>();
        for (NafezIndex.Doc d : idx.byCategory(cat, catStore, 400)) items.add(docMap(d));
        String title = NafezIndex.CATS[cat] + (catStore.isEmpty() ? "" : " — " + storeName(catStore));
        showProducts(items, title);
        // store filter above the results
        FlowPane chips = new FlowPane(8, 8);
        chips.setPrefWrapLength(1100);
        Map<String, Integer> byStore = idx.storesInCategory(cat);
        Button all = new Button("كل المتاجر");
        all.setFont(Font.font("SansSerif", 12));
        all.setStyle("-fx-background-color: " + (catStore.isEmpty() ? ACC : "#FFFFFF") + "; -fx-text-fill: "
                + (catStore.isEmpty() ? "white" : INK) + "; -fx-background-radius: 14; -fx-padding: 6 12 6 12; -fx-cursor: hand;");
        all.setOnAction(e -> { catStore = ""; showCategory(cat); });
        chips.getChildren().add(all);
        for (String sid : byStore.keySet()) {
            Button b = new Button(storeName(sid) + " (" + byStore.get(sid) + ")");
            b.setFont(Font.font("SansSerif", 12));
            boolean on = sid.equals(catStore);
            b.setStyle("-fx-background-color: " + (on ? ACC : "#FFFFFF") + "; -fx-text-fill: "
                    + (on ? "white" : INK) + "; -fx-background-radius: 14; -fx-padding: 6 12 6 12; -fx-cursor: hand;");
            b.setOnAction(e -> { catStore = sid; showCategory(cat); });
            chips.getChildren().add(b);
        }
        content.getChildren().add(1, chips);
    }

    Map<String, Object> docMap(NafezIndex.Doc d) {
        Map<String, Object> m = new HashMap<>();
        m.put("name", d.name);
        m.put("price", d.price > 0 ? Feed.money(d.price) : "—");
        m.put("image", d.img);
        m.put("url", d.url);
        m.put("available", d.price > 0);
        m.put("store", storeName(d.store));
        return m;
    }

    static String cleanRow(String s) {
        if (s == null) return "";
        String t = s.replace("&amp;", "&").replace("&quot;", "\"").replace("&#39;", "'")
                .replace("&apos;", "'").replace("&nbsp;", " ").replace("&lt;", "<").replace("&gt;", ">");
        StringBuilder out = new StringBuilder();
        int i = 0;
        while (i < t.length()) {
            int amp = t.indexOf("&#", i);
            if (amp < 0) { out.append(t.substring(i)); break; }
            out.append(t, i, amp);
            int semi = t.indexOf(';', amp);
            if (semi < 0) { out.append(t.substring(amp)); break; }
            try {
                String num = t.substring(amp + 2, semi);
                int cp = num.startsWith("x") || num.startsWith("X") ? Integer.parseInt(num.substring(1), 16) : Integer.parseInt(num);
                out.appendCodePoint(cp);
            } catch (Exception e) { out.append(t, amp, semi + 1); }
            i = semi + 1;
        }
        return out.toString().replace('\t', ' ').replace('\n', ' ').replace('\r', ' ').trim();
    }

    String storeName(String id) {
        for (Map<String, Object> s : sources) if (id.equals(String.valueOf(s.get("id")))) return String.valueOf(s.get("name"));
        return id;
    }

    void searchIndex(String q) {
        onHome = false;
        if (idx == null) { showMessage("فهرس البحث لسه بيتجهّز… جرّب بعد شوية"); return; }
        List<Map<String, Object>> items = new ArrayList<>();
        for (NafezIndex.Hit h : idx.search(q, 200)) items.add(docMap(h.doc));
        showProducts(items, "نتيجة البحث: " + q);
        Label note = new Label("فيه كذا متجر كمان بيفتح جوه التطبيق ومش داخل في البحث — من قائمة المتاجر فوق.");
        note.setFont(Font.font("SansSerif", 12));
        note.setTextFill(Color.web(ACC));
        note.setWrapText(true);
        content.getChildren().add(note);
    }

    void showSections() {
        content.getChildren().clear();
        FlowPane grid = new FlowPane(14, 14);
        grid.setPrefWrapLength(1100);
        List<Object> secs = (List<Object>) currentTree.get("sections");
        for (Object o : secs) {
            Map<String, Object> sec = (Map<String, Object>) o;
            VBox card = new VBox(4);
            card.setPrefWidth(350);
            card.setPadding(new Insets(14, 16, 14, 16));
            card.setBackground(new Background(new BackgroundFill(Color.web(SURF), new CornerRadii(10), Insets.EMPTY)));
            card.setStyle("-fx-border-color: " + LINE + "; -fx-border-radius: 10; -fx-cursor: hand;");
            Label t = new Label(String.valueOf(sec.get("title")));
            t.setFont(ar(17));
            t.setTextFill(Color.web(INK));
            Label sub = new Label(String.valueOf(sec.get("subtitle")));
            sub.setFont(Font.font("SansSerif", 12));
            sub.setTextFill(Color.web(MUT));
            card.getChildren().addAll(t, sub);
            card.setOnMouseClicked(e -> openSection(sec));
            grid.getChildren().add(card);
        }
        content.getChildren().add(grid);
    }

    void openSection(Map<String, Object> sec) {
        showMessage("بيحمّل المنتجات…");
        final Map<String, Object> src = currentSource;
        new Thread(() -> {
            try {
                List<Map<String, Object>> items = Feed.products(src, String.valueOf(sec.get("handle")));
                Platform.runLater(() -> showProducts(items, String.valueOf(sec.get("title"))));
            } catch (Exception ex) {
                Platform.runLater(() -> showMessage("مش قادر يجيب المنتجات دلوقتي — " + ex.getMessage()));
            }
        }).start();
    }

    void searchProducts(final String q) {
        showMessage("بيدوّر على «" + q + "»…");
        final Map<String, Object> src = currentSource;
        new Thread(() -> {
            try {
                List<Map<String, Object>> items = Feed.search(src, q);
                Platform.runLater(() -> showProducts(items, "نتيجة البحث: " + q));
            } catch (Exception ex) {
                Platform.runLater(() -> showMessage("البحث فشل — " + ex.getMessage()));
            }
        }).start();
    }

    void showProducts(List<Map<String, Object>> items, String title) {
        lastItems = items;
        lastTitle = title;
        content.getChildren().clear();
        HBox head = new HBox(12);
        head.setAlignment(Pos.CENTER_RIGHT);
        Label t = new Label(title + "  (" + items.size() + ")");
        t.setFont(ar(19));
        t.setTextFill(Color.web(INK));
        Region sp = new Region();
        HBox.setHgrow(sp, Priority.ALWAYS);
        Button back = new Button("رجوع ‹");
        back.setOnAction(e -> showSections());
        head.getChildren().addAll(t, sp, back);

        FlowPane grid = new FlowPane(12, 12);
        grid.setPrefWrapLength(1100);
        for (Map<String, Object> p : items) {
            VBox card = new VBox(6);
            card.setPrefWidth(240);
            card.setPadding(new Insets(10));
            card.setBackground(new Background(new BackgroundFill(Color.web(SURF), new CornerRadii(10), Insets.EMPTY)));
            card.setStyle("-fx-border-color: " + LINE + "; -fx-border-radius: 10; -fx-cursor: hand;");
            String img = String.valueOf(p.get("image"));
            ImageView iv = new ImageView();
            iv.setFitWidth(210);
            iv.setFitHeight(150);
            iv.setPreserveRatio(true);
            if (img != null && img.startsWith("http")) {
                iv.setImage(new Image(img, 210, 150, true, true, true));
            }
            Label name = new Label(String.valueOf(p.get("name")));
            name.setWrapText(true);
            name.setFont(Font.font("SansSerif", 12));
            name.setTextFill(Color.web(INK));
            Label price = new Label(String.valueOf(p.get("price")));
            price.setFont(Font.font("SansSerif", 15));
            price.setTextFill(Color.web(INK));
            card.getChildren().addAll(iv, name, price);
            Object st = p.get("store");
            if (st != null && !String.valueOf(st).isEmpty()) {
                Label sl = new Label(String.valueOf(st));
                sl.setFont(Font.font("SansSerif", 11));
                sl.setTextFill(Color.web(ACC));
                card.getChildren().add(sl);
            }
            if (!Boolean.TRUE.equals(p.get("available"))) {
                Label out = new Label("غير متاح");
                out.setTextFill(Color.web(ACC));
                out.setFont(Font.font("SansSerif", 11));
                card.getChildren().add(out);
            }
            card.setOnMouseClicked(e -> showDetail(p));
            grid.getChildren().add(card);
        }
        content.getChildren().addAll(head, grid);
    }

    void showDetail(Map<String, Object> p) {
        content.getChildren().clear();
        HBox head = new HBox(12);
        head.setAlignment(Pos.CENTER_RIGHT);
        Region sp = new Region();
        HBox.setHgrow(sp, Priority.ALWAYS);
        Button back = new Button("رجوع ‹");
        back.setOnAction(e -> showProducts(lastItems, lastTitle));
        head.getChildren().addAll(sp, back);

        HBox body = new HBox(24);
        body.setPadding(new Insets(12));
        ImageView iv = new ImageView();
        iv.setFitWidth(380);
        iv.setFitHeight(320);
        iv.setPreserveRatio(true);
        String img = String.valueOf(p.get("image"));
        if (img != null && img.startsWith("http")) iv.setImage(new Image(img, 380, 320, true, true, true));

        VBox info = new VBox(12);
        info.setPrefWidth(600);
        Label name = new Label(String.valueOf(p.get("name")));
        name.setWrapText(true);
        name.setFont(ar(18));
        name.setTextFill(Color.web(INK));
        Label price = new Label(String.valueOf(p.get("price")));
        price.setFont(ar(26));
        price.setTextFill(Color.web(INK));
        boolean ok = Boolean.TRUE.equals(p.get("available"));
        Label stock = new Label(ok ? "متاح في المتجر" : "غير متاح دلوقتي");
        stock.setTextFill(Color.web(ok ? GREEN : ACC));
        stock.setFont(Font.font("SansSerif", 14));
        Label desc = new Label(String.valueOf(p.get("desc")));
        desc.setWrapText(true);
        desc.setFont(Font.font("SansSerif", 13));
        desc.setTextFill(Color.web(MUT));
        Button open = new Button("افتح الصفحة على المتجر (جوه التطبيق)");
        open.setStyle("-fx-background-color: " + ACC + "; -fx-text-fill: white; -fx-padding: 10 18 10 18; -fx-background-radius: 8; -fx-cursor: hand;");
        open.setOnAction(e -> openSite(String.valueOf(p.get("url")), String.valueOf(p.get("name"))));
        info.getChildren().addAll(name, price, stock, desc, open);
        body.getChildren().addAll(iv, info);
        content.getChildren().addAll(head, body);
    }

    void openSite(String url, String name) {
        WebView wv = new WebView();
        WebEngine eng = wv.getEngine();
        HBox bar = new HBox(8);
        bar.setAlignment(Pos.CENTER_RIGHT);
        bar.setPadding(new Insets(6, 12, 6, 12));
        bar.setBackground(new Background(new BackgroundFill(Color.web(SURF), CornerRadii.EMPTY, Insets.EMPTY)));
        Button back = new Button("رجوع ‹");
        back.setOnAction(e -> {
            if (eng.getHistory().getCurrentIndex() > 0) eng.getHistory().go(-1);
        });
        Button reload = new Button("تحديث");
        reload.setOnAction(e -> eng.reload());
        Button close = new Button("إغلاق");
        close.setOnAction(e -> showSections());
        Label where = new Label(url);
        where.setFont(Font.font("SansSerif", 11));
        where.setTextFill(Color.web(MUT));
        Region sp = new Region();
        HBox.setHgrow(sp, Priority.ALWAYS);
        bar.getChildren().addAll(back, reload, close, sp, where);
        VBox page = new VBox(bar, wv);
        VBox.setVgrow(wv, Priority.ALWAYS);
        eng.load(url);
        main.setCenter(page);
    }

    void showMessage(String msg) {
        content.getChildren().clear();
        Label l = new Label(msg);
        l.setFont(Font.font("SansSerif", 15));
        l.setTextFill(Color.web(MUT));
        content.getChildren().add(l);
        main.setCenter(new ScrollPane(content));
    }

    void checkVersion() {
        new Thread(() -> {
            try {
                Map<String, Object> o = (Map<String, Object>) Json.parse(Feed.get(
                        "https://drive.usercontent.google.com/download?id=17uLLoGyxVI0aMFluG-ufdoYe5RoIGNbA&export=download&confirm=t"));
                int latest = (int) ((Double) o.get("latest_version_code")).doubleValue();
                String name = String.valueOf(o.get("latest_version_name"));
                if (latest > BuildInfo.CODE) {
                    Platform.runLater(() -> {
                        banner.setText("فيه نسخة أحدث (" + name + ") — ابنِ نسخة جديدة من المشروع: 2-Build-JAR.bat");
                        banner.setVisible(true);
                        banner.setManaged(true);
                    });
                }
            } catch (Exception ig) {
            }
        }).start();
    }

    // ---------- floating support button ----------
    javafx.scene.Node supportFab() {
        javafx.scene.shape.Circle disc = new javafx.scene.shape.Circle(29);
        disc.setFill(Color.web("#D0473E"));
        javafx.scene.shape.SVGPath band = new javafx.scene.shape.SVGPath();
        band.setContent("M -11 3 A 11 11 0 0 1 11 3");
        band.setFill(null);
        band.setStroke(Color.WHITE);
        band.setStrokeWidth(2.4);
        band.setStrokeLineCap(javafx.scene.shape.StrokeLineCap.ROUND);
        javafx.scene.shape.Circle cupL = new javafx.scene.shape.Circle(3.2);
        cupL.setTranslateX(-11); cupL.setTranslateY(8); cupL.setFill(Color.WHITE);
        javafx.scene.shape.Circle cupR = new javafx.scene.shape.Circle(3.2);
        cupR.setTranslateX(11); cupR.setTranslateY(8); cupR.setFill(Color.WHITE);
        javafx.scene.shape.SVGPath boom = new javafx.scene.shape.SVGPath();
        boom.setContent("M -11 8 Q -11 15 -3 15");
        boom.setFill(null);
        boom.setStroke(Color.WHITE);
        boom.setStrokeWidth(2.0);
        boom.setStrokeLineCap(javafx.scene.shape.StrokeLineCap.ROUND);
        javafx.scene.shape.Circle mic = new javafx.scene.shape.Circle(1.8);
        mic.setTranslateX(-3); mic.setTranslateY(15); mic.setFill(Color.WHITE);
        javafx.scene.Group glyph = new javafx.scene.Group(band, cupL, cupR, boom, mic);
        StackPane fab = new StackPane(disc, glyph);
        fab.setMaxSize(58, 58);
        fab.setPrefSize(58, 58);
        fab.setEffect(new javafx.scene.effect.DropShadow(10, 0, 3, Color.rgb(0, 0, 0, 0.35)));
        StackPane.setAlignment(fab, Pos.BOTTOM_LEFT);
        StackPane.setMargin(fab, new Insets(0, 0, 76, 16));

        final double[] drag = new double[4];
        final boolean[] moved = {false};
        fab.setOnMousePressed(e -> {
            drag[0] = e.getSceneX(); drag[1] = e.getSceneY();
            drag[2] = fab.getTranslateX(); drag[3] = fab.getTranslateY();
            moved[0] = false;
        });
        fab.setOnMouseDragged(e -> {
            double dx = e.getSceneX() - drag[0], dy = e.getSceneY() - drag[1];
            if (Math.abs(dx) > 5 || Math.abs(dy) > 5) moved[0] = true;
            fab.setTranslateX(drag[2] + dx);
            fab.setTranslateY(drag[3] + dy);
        });
        fab.setOnMouseReleased(e -> {
            if (moved[0]) {
                try {
                    java.util.prefs.Preferences pr = java.util.prefs.Preferences.userNodeForPackage(Desktop.class);
                    pr.putDouble("fabX", fab.getTranslateX());
                    pr.putDouble("fabY", fab.getTranslateY());
                } catch (Throwable ig) { }
            } else {
                supportPopup();
            }
        });
        try {
            java.util.prefs.Preferences pr = java.util.prefs.Preferences.userNodeForPackage(Desktop.class);
            fab.setTranslateX(pr.getDouble("fabX", 0));
            fab.setTranslateY(pr.getDouble("fabY", 0));
        } catch (Throwable ig) { }

        javafx.animation.ScaleTransition st = new javafx.animation.ScaleTransition(Duration.millis(1100), fab);
        st.setFromX(1); st.setFromY(1); st.setToX(1.05); st.setToY(1.05);
        st.setCycleCount(javafx.animation.Animation.INDEFINITE);
        st.setAutoReverse(true);
        st.play();
        return fab;
    }

    void supportPopup() {
        final StackPane overlay = new StackPane();
        overlay.setStyle("-fx-background-color: rgba(0,0,0,0.35);");
        VBox box = new VBox(10);
        box.setPadding(new Insets(18));
        box.setNodeOrientation(javafx.geometry.NodeOrientation.RIGHT_TO_LEFT);
        box.setStyle("-fx-background-color: #F7F7F7;");
        Label title = new Label("الدعم الفني");
        title.setFont(Font.font("SansSerif", javafx.scene.text.FontWeight.BOLD, 19));
        title.setTextFill(Color.web(INK));
        Label sub = new Label("اتصل بينا أو كلّمنا على واتساب");
        sub.setFont(Font.font("SansSerif", 13));
        sub.setTextFill(Color.web(MUT));
        box.getChildren().addAll(title, sub);
        List<Map<String, Object>> nums = supportNumbers();
        for (Map<String, Object> row : nums) {
            final String phone = String.valueOf(row.get("phone"));
            final String wa = String.valueOf(row.get("whatsapp"));
            Label num = new Label(phone);
            num.setFont(Font.font("SansSerif", javafx.scene.text.FontWeight.BOLD, 20));
            num.setTextFill(Color.web(INK));
            final Button copy = new Button("نسخ الرقم");
            copy.setStyle("-fx-background-color: #C2381F; -fx-text-fill: white; -fx-background-radius: 18; -fx-padding: 8 18 8 18;");
            copy.setOnAction(e -> {
                javafx.scene.input.ClipboardContent cc = new javafx.scene.input.ClipboardContent();
                cc.putString(phone);
                javafx.scene.input.Clipboard.getSystemClipboard().setContent(cc);
                copy.setText("اتنسخ");
            });
            Button whats = new Button("واتساب");
            whats.setStyle("-fx-background-color: #1FA855; -fx-text-fill: white; -fx-background-radius: 18; -fx-padding: 8 18 8 18;");
            whats.setOnAction(e -> { root.getChildren().remove(overlay); openSite("https://wa.me/" + wa, "واتساب"); });
            HBox acts = new HBox(8, copy, whats);
            acts.setAlignment(Pos.CENTER);
            VBox one = new VBox(6, num, acts);
            one.setAlignment(Pos.CENTER);
            one.setPadding(new Insets(10, 0, 6, 0));
            box.getChildren().add(one);
        }
        if (nums.isEmpty()) {
            Label none = new Label("أرقام الدعم هتتضاف");
            none.setTextFill(Color.web(MUT));
            box.getChildren().add(none);
        }
        Button close = new Button("إغلاق");
        close.setStyle("-fx-background-color: #12173A; -fx-text-fill: white; -fx-background-radius: 18; -fx-padding: 8 18 8 18;");
        close.setOnAction(e -> root.getChildren().remove(overlay));
        box.getChildren().add(close);
        box.setMaxSize(360, Region.USE_PREF_SIZE);
        box.setStyle("-fx-background-color: #F7F7F7; -fx-background-radius: 16;");
        overlay.getChildren().add(box);
        overlay.setOnMouseClicked(e -> { if (e.getTarget() == overlay) root.getChildren().remove(overlay); });
        root.getChildren().add(overlay);
    }

    List<Map<String, Object>> supportNumbers() {
        List<Map<String, Object>> out = new ArrayList<Map<String, Object>>();
        try {
            Map<String, Object> o = (Map<String, Object>) Json.parse(readResource("/assets/support.json"));
            List<Object> arr = (List<Object>) o.get("support");
            for (Object one : arr) {
                Map<String, Object> m = (Map<String, Object>) one;
                if (m.get("phone") != null) out.add(m);
            }
        } catch (Throwable ig) { }
        return out;
    }

    static String readResource(String path) throws Exception {
        InputStream in = Desktop.class.getResourceAsStream(path);
        if (in == null) throw new Exception("missing " + path);
        ByteArrayOutputStream bo = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int n;
        while ((n = in.read(buf)) > 0) bo.write(buf, 0, n);
        in.close();
        return new String(bo.toByteArray(), StandardCharsets.UTF_8);
    }

    // ---------- feed ----------
    static class Feed {
        static String get(String url) throws Exception {
            HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
            c.setConnectTimeout(15000);
            c.setReadTimeout(25000);
            c.setRequestProperty("User-Agent", "NafezDesktop/" + BuildInfo.NAME);
            c.setInstanceFollowRedirects(true);
            InputStream in = c.getInputStream();
            ByteArrayOutputStream bo = new ByteArrayOutputStream();
            byte[] buf = new byte[16384];
            int n;
            while ((n = in.read(buf)) > 0) bo.write(buf, 0, n);
            in.close();
            return new String(bo.toByteArray(), StandardCharsets.UTF_8);
        }

        static String base(Map<String, Object> src) {
            String b = String.valueOf(src.get("base"));
            if (b.endsWith("/")) b = b.substring(0, b.length() - 1);
            Object loc = src.get("locale");
            if (loc != null && !String.valueOf(loc).isEmpty()) b = b + "/" + loc;
            return b;
        }

        static List<Map<String, Object>> products(Map<String, Object> src, String handle) throws Exception {
            String api = String.valueOf(src.get("api"));
            String url = "woo".equals(api)
                    ? base(src) + "/wp-json/wc/store/products?category=" + enc(handle) + "&per_page=100&page=1&orderby=date&order=desc"
                    : base(src) + "/collections/" + enc(handle) + "/products.json?limit=250&page=1";
            return parse(get(url), api, src);
        }

        static List<Map<String, Object>> search(Map<String, Object> src, String q) throws Exception {
            String api = String.valueOf(src.get("api"));
            String url = "woo".equals(api)
                    ? base(src) + "/wp-json/wc/store/products?per_page=100&page=1&search=" + enc(q)
                    : base(src) + "/products.json?limit=250&page=1";
            List<Map<String, Object>> out = new ArrayList<>();
            String ql = q.toLowerCase();
            for (Map<String, Object> p : parse(get(url), api, src)) {
                if (String.valueOf(p.get("name")).toLowerCase().contains(ql)) out.add(p);
            }
            return out;
        }

        static String enc(String s) {
            try {
                return URLEncoder.encode(s, "UTF-8");
            } catch (Exception e) {
                return s;
            }
        }

        static String strip(String html) {
            String t = html.replaceAll("(?is)<style.*?</style>", " ").replaceAll("(?is)<script.*?</script>", " ")
                    .replaceAll("<[^>]+>", " ").replace("&nbsp;", " ").replace("&amp;", "&")
                    .replace("&quot;", "\"").replaceAll("\\s+", " ").trim();
            return t.length() > 600 ? t.substring(0, 600) + "…" : t;
        }

        static List<Map<String, Object>> parse(String body, String api, Map<String, Object> src) throws Exception {
            Object rootObj = Json.parse(body);
            List<Object> arr = rootObj instanceof List ? (List<Object>) rootObj
                    : (List<Object>) ((Map<String, Object>) rootObj).get("products");
            List<Map<String, Object>> out = new ArrayList<>();
            if (arr == null) return out;
            double clampMedian = pageMedian(arr, api);
            for (Object o : arr) {
                Map<String, Object> m = (Map<String, Object>) o;
                Map<String, Object> p = new HashMap<>();
                if ("woo".equals(api)) {
                    p.put("name", m.get("name"));
                    String price = "—";
                    Object pr = m.get("prices");
                    if (pr instanceof Map) {
                        Map<String, Object> pm = (Map<String, Object>) pr;
                        Object pp = pm.get("price");
                        Object mu = pm.get("currency_minor_unit");
                        double div = 1.0;
                        int units = mu == null ? 2 : (int) Double.parseDouble(String.valueOf(mu));
                        for (int k = 0; k < units; k++) div *= 10.0;
                        if (pp != null) {
                            double raw = Double.parseDouble(String.valueOf(pp)) / div;
                            if (raw > 0) price = money(clampPrice(raw, clampMedian));   // 0 means the store has no price yet
                        }
                    }
                    p.put("price", price);
                    p.put("available", m.get("is_in_stock"));
                    p.put("url", m.get("permalink"));
                    p.put("desc", strip(String.valueOf(m.get("short_description") == null ? "" : m.get("short_description"))));
                    Object imgs = m.get("images");
                    if (imgs instanceof List && !((List<Object>) imgs).isEmpty())
                        p.put("image", ((Map<String, Object>) ((List<Object>) imgs).get(0)).get("src"));
                } else {
                    p.put("name", m.get("title"));
                    String price = "—";
                    Object vars = m.get("variants");
                    if (vars instanceof List && !((List<Object>) vars).isEmpty()) {
                        Map<String, Object> v0 = (Map<String, Object>) ((List<Object>) vars).get(0);
                        Object pp = v0.get("price");
                        if (pp != null) {
                            double raw = Double.parseDouble(String.valueOf(pp));
                            if (raw > 0) price = money(clampPrice(raw, clampMedian));
                        }
                        p.put("available", v0.get("available"));
                    }
                    p.put("price", price);
                    p.put("url", base(src) + "/products/" + m.get("handle"));
                    p.put("desc", strip(String.valueOf(m.get("body_html") == null ? "" : m.get("body_html"))));
                    Object imgs = m.get("images");
                    if (imgs instanceof List && !((List<Object>) imgs).isEmpty())
                        p.put("image", ((Map<String, Object>) ((List<Object>) imgs).get(0)).get("src"));
                }
                out.add(p);
            }
            return out;
        }

        // A store that lists a 1,650 EGP printer as 165,000 has a currency-unit
        // mistake. Compare with the median of the same page: more than 50x the
        // median, and dividing by 100 lands back in the page's normal range,
        // means it is a unit mistake. Expensive-but-real items stay as they are.
        static double clampPrice(double price, double median) {
            if (median <= 0 || price <= median * 50) return price;
            double fixed = price / 100.0;
            if (fixed >= median * 0.2 && fixed <= median * 5) return fixed;
            return price;
        }

        static double pageMedian(List<Object> arr, String api) {
            List<Double> ps = new ArrayList<>();
            for (Object o : arr) {
                try {
                    Map<String, Object> m = (Map<String, Object>) o;
                    if ("woo".equals(api)) {
                        Map<String, Object> pr = (Map<String, Object>) m.get("prices");
                        if (pr == null || pr.get("price") == null) continue;
                        double div = 1.0;
                        Object mu = pr.get("currency_minor_unit");
                        int units = mu == null ? 2 : (int) Double.parseDouble(String.valueOf(mu));
                        for (int k = 0; k < units; k++) div *= 10.0;
                        ps.add(Double.parseDouble(String.valueOf(pr.get("price"))) / div);
                    } else {
                        List<Object> vars = (List<Object>) m.get("variants");
                        if (vars == null || vars.isEmpty()) continue;
                        Object pp = ((Map<String, Object>) vars.get(0)).get("price");
                        if (pp != null) ps.add(Double.parseDouble(String.valueOf(pp)));
                    }
                } catch (Throwable ig) {
                }
            }
            if (ps.size() < 5) return 0;
            Collections.sort(ps);
            return ps.get(ps.size() / 2);
        }

        static String money(double v) {
            return String.format(Locale.US, "%,.0f", v) + " ج.م";
        }
    }

    // ---------- tiny JSON parser ----------
    static class Json {
        private final String s;
        private int i;

        private Json(String s) {
            this.s = s;
        }

        static Object parse(String s) throws Exception {
            Json j = new Json(s);
            j.ws();
            return j.value();
        }

        private void ws() {
            while (i < s.length() && Character.isWhitespace(s.charAt(i))) i++;
        }

        private Object value() throws Exception {
            ws();
            char c = s.charAt(i);
            if (c == '{') return object();
            if (c == '[') return array();
            if (c == '"') return string();
            if (s.startsWith("true", i)) { i += 4; return Boolean.TRUE; }
            if (s.startsWith("false", i)) { i += 5; return Boolean.FALSE; }
            if (s.startsWith("null", i)) { i += 4; return null; }
            return number();
        }

        private Map<String, Object> object() throws Exception {
            Map<String, Object> m = new LinkedHashMap<>();
            i++;
            ws();
            if (s.charAt(i) == '}') { i++; return m; }
            while (true) {
                ws();
                String k = string();
                ws();
                i++;
                m.put(k, value());
                ws();
                char c = s.charAt(i);
                if (c == ',') { i++; continue; }
                if (c == '}') { i++; return m; }
                throw new Exception("bad object at " + i);
            }
        }

        private List<Object> array() throws Exception {
            List<Object> l = new ArrayList<>();
            i++;
            ws();
            if (s.charAt(i) == ']') { i++; return l; }
            while (true) {
                l.add(value());
                ws();
                char c = s.charAt(i);
                if (c == ',') { i++; continue; }
                if (c == ']') { i++; return l; }
                throw new Exception("bad array at " + i);
            }
        }

        private String string() throws Exception {
            i++;
            StringBuilder sb = new StringBuilder();
            while (true) {
                char c = s.charAt(i++);
                if (c == '"') return sb.toString();
                if (c == '\\') {
                    char e = s.charAt(i++);
                    switch (e) {
                        case 'n': sb.append('\n'); break;
                        case 't': sb.append('\t'); break;
                        case 'r': sb.append('\r'); break;
                        case 'u':
                            sb.append((char) Integer.parseInt(s.substring(i, i + 4), 16));
                            i += 4;
                            break;
                        default: sb.append(e);
                    }
                } else sb.append(c);
            }
        }

        private Double number() {
            int st = i;
            while (i < s.length() && "-+.eE0123456789".indexOf(s.charAt(i)) >= 0) i++;
            return Double.valueOf(s.substring(st, i));
        }
    }

    public static void main(String[] args) {
        for (int i = 0; i < args.length; i++) {
            if ("--shot".equals(args[i]) && i + 1 < args.length) shotPath = args[++i];
            else if ("--delay".equals(args[i]) && i + 1 < args.length) shotDelay = Long.parseLong(args[++i]);
            else if ("--open-first".equals(args[i])) openFirst = true;
            else if ("--open-site".equals(args[i]) && i + 1 < args.length) openSiteUrl = args[++i];
            else if ("--support".equals(args[i])) openSupport = true;
            else if ("--source".equals(args[i]) && i + 1 < args.length) srcIdArg = args[++i];
            else if ("--search".equals(args[i]) && i + 1 < args.length) searchArg = args[++i];
            else if ("--cat".equals(args[i]) && i + 1 < args.length) catArg = Integer.parseInt(args[++i]);
        }
        launch(args);
    }
}
