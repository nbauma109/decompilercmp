package se.kth.runner;

import java.io.File;

public class Main {
    public static void main(String[] args) {
        if (args.length < 2) {
            System.err.println("Usage: Main <classFile> <outputDir> [cl] [classpath...]");
            System.exit(1);
        }
        File in = new File(args[0]);
        File outDir = new File(args[1]);
        org.benf.cfr.reader.Main.main(new String[]{in.getAbsolutePath(), "--outputdir", outDir.getAbsolutePath()});
    }
}
