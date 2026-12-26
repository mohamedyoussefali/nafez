package nafez;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

// One JAR for Windows, Linux and macOS. The JavaFX libraries for all three
// platforms live inside this JAR under natives/<platform>/. On start we unpack
// the folder that matches this machine, then start the app again with that
// folder on java.library.path, so JavaFX finds its own native files.
public final class Launcher {

    public static void main(String[] args) throws Exception {
        String ready = System.getProperty("nafez.natives");
        if (ready != null) {
            Desktop.main(args);
            return;
        }
        String plat = platform();
        File self = selfJar();
        File dir = unpack(self, plat);
        String java = System.getProperty("java.home") + File.separator + "bin" + File.separator + exe();

        List<String> cmd = new ArrayList<String>();
        cmd.add(java);
        cmd.add("-Djava.library.path=" + dir.getAbsolutePath());
        cmd.add("-Dnafez.natives=" + dir.getAbsolutePath());
        cmd.add("-cp");
        cmd.add(self.getAbsolutePath());
        cmd.add("nafez.Launcher");
        for (String a : args) cmd.add(a);

        ProcessBuilder pb = new ProcessBuilder(cmd);
        pb.inheritIO();
        if (isWindows()) {
            String path = pb.environment().get("PATH");
            pb.environment().put("PATH", dir.getAbsolutePath() + ";" + (path == null ? "" : path));
        }
        System.exit(pb.start().waitFor());
    }

    static boolean isWindows() {
        return System.getProperty("os.name").toLowerCase().contains("win");
    }

    static String exe() {
        // a console window only appears when this was started with java.exe
        if (isWindows()) return System.console() == null ? "javaw.exe" : "java.exe";
        return "java";
    }

    static String platform() {
        String os = System.getProperty("os.name").toLowerCase();
        String arch = System.getProperty("os.arch").toLowerCase();
        if (os.contains("win")) return "win-x64";
        if (os.contains("mac") || os.contains("darwin")) return arch.contains("aarch64") ? "mac-aarch64" : "mac-x64";
        return arch.contains("aarch64") ? "linux-aarch64" : "linux-x64";
    }

    static File selfJar() throws Exception {
        File f = new File(Launcher.class.getProtectionDomain().getCodeSource().getLocation().toURI());
        if (f.isFile()) return f;
        throw new IllegalStateException("run this from the JAR file, not from a folder of classes");
    }

    static File unpack(File jar, String plat) throws Exception {
        File base = new File(System.getProperty("user.home"), ".nafez");
        File dir = new File(base, "javafx-17.0.13-" + plat);
        File done = new File(dir, ".complete");
        if (done.isFile()) return dir;
        if (!dir.isDirectory() && !dir.mkdirs()) {
            dir = new File(System.getProperty("java.io.tmpdir"), "nafez-javafx-" + plat);
            dir.mkdirs();
        }
        String prefix = "natives/" + plat + "/";
        ZipFile zf = new ZipFile(jar);
        try {
            Enumeration<? extends ZipEntry> en = zf.entries();
            int n = 0;
            while (en.hasMoreElements()) {
                ZipEntry e = en.nextElement();
                String name = e.getName();
                if (!name.startsWith(prefix) || e.isDirectory()) continue;
                File out = new File(dir, name.substring(prefix.length()));
                InputStream in = zf.getInputStream(e);
                OutputStream os = new FileOutputStream(out);
                try {
                    byte[] buf = new byte[65536];
                    int r;
                    while ((r = in.read(buf)) > 0) os.write(buf, 0, r);
                } finally {
                    os.close();
                    in.close();
                }
                out.setReadable(true, true);
                n++;
            }
            if (n == 0) throw new IllegalStateException("this JAR has no JavaFX files for " + plat);
        } finally {
            zf.close();
        }
        new FileOutputStream(done).close();
        return dir;
    }
}
