package se.kth.runner;

import jadx.api.JadxArgs;
import jadx.api.JadxDecompiler;
import jadx.api.JavaClass;

import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.nio.charset.StandardCharsets;

public class Main {
    public static void main(String[] args) throws Exception {
        if (args.length < 3) {
            System.err.println("Usage: Main <classFile> <outputDir> <cl> [classpath...]");
            System.exit(1);
        }
        File in = new File(args[0]);
        File outDir = new File(args[1]);
        String cl = args[2];

        JadxArgs jadxArgs = new JadxArgs();
        jadxArgs.setSkipResources(true);
        jadxArgs.getInputFiles().add(in);
        jadxArgs.setOutDir(outDir);

        try (JadxDecompiler jadx = new JadxDecompiler(jadxArgs)) {
            jadx.load();
            String expectedFullName = cl.replace('/', '.');
            for (JavaClass cls : jadx.getClasses()) {
                if (cls.getFullName().equals(expectedFullName) || jadx.getClasses().size() == 1) {
                    String code = cls.getCode();
                    File outFile = new File(outDir, cl + ".java");
                    if (outFile.getParentFile() != null) {
                        outFile.getParentFile().mkdirs();
                    }
                    try (Writer w = new OutputStreamWriter(new FileOutputStream(outFile), StandardCharsets.UTF_8)) {
                        w.write(code);
                    }
                    return;
                }
            }
        }
        throw new IllegalStateException("Class not found in JADX output: " + cl);
    }
}
