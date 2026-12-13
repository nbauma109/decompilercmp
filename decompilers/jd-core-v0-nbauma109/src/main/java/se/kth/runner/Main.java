package se.kth.runner;

import jd.core.preferences.Preferences;
import jd.core.printer.PrinterImpl;
import jd.core.process.DecompilerImpl;
import org.jd.core.v1.api.loader.Loader;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

public class Main {
    public static void main(String[] args) throws Exception {
        if (args.length < 3) {
            System.err.println("Usage: Main <classFile> <outputDir> <cl> [classpath...]");
            System.exit(1);
        }
        File in = new File(args[0]);
        File outDir = new File(args[1]);
        String cl = args[2];

        String inPath = in.getAbsolutePath();
        String suffix = cl + ".class";
        File inBase = inPath.endsWith(suffix)
                ? new File(inPath.substring(0, inPath.length() - suffix.length()))
                : in.getParentFile();

        Loader loader = new Loader() {
            private File resolve(String s) {
                String rel = s.endsWith(".class") ? s : s + ".class";
                return rel.startsWith("/") ? new File(rel) : new File(inBase, rel);
            }

            @Override
            public byte[] load(String s) throws IOException {
                File file = resolve(s);
                return Files.readAllBytes(file.toPath());
            }

            @Override
            public boolean canLoad(String s) {
                File file = resolve(s);
                return file.exists() && file.isFile();
            }
        };

        Preferences preferences = new Preferences();
        PrinterImpl printer = new PrinterImpl(preferences);
        String decompiledOutput = printer.buildDecompiledOutput(loader, cl, preferences, new DecompilerImpl());

        File outFile = new File(outDir, cl + ".java");
        if (outFile.getParentFile() != null) {
            outFile.getParentFile().mkdirs();
        }
        try (Writer w = new OutputStreamWriter(new FileOutputStream(outFile), StandardCharsets.UTF_8)) {
            w.write(decompiledOutput);
        }
    }
}
