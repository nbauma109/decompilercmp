package se.kth.runner;

import com.strobel.assembler.InputTypeLoader;
import com.strobel.assembler.metadata.MetadataSystem;
import com.strobel.assembler.metadata.TypeDefinition;
import com.strobel.assembler.metadata.TypeReference;
import com.strobel.decompiler.DecompilationOptions;
import com.strobel.decompiler.DecompilerSettings;
import com.strobel.decompiler.PlainTextOutput;

import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStreamWriter;
import java.io.StringWriter;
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

        DecompilerSettings settings = DecompilerSettings.javaDefaults();
        MetadataSystem metadataSystem = new MetadataSystem(new InputTypeLoader());
        TypeReference type = metadataSystem.lookupType(in.getCanonicalPath());
        TypeDefinition resolvedType = type != null ? type.resolve() : null;
        if (resolvedType == null) {
            throw new IllegalStateException("Unable to resolve type: " + in.getCanonicalPath());
        }

        DecompilationOptions options = new DecompilationOptions();
        options.setSettings(settings);
        options.setFullDecompilation(true);

        StringWriter sw = new StringWriter();
        settings.getLanguage().decompileType(resolvedType, new PlainTextOutput(sw), options);

        File outFile = new File(outDir, cl + ".java");
        if (outFile.getParentFile() != null) {
            outFile.getParentFile().mkdirs();
        }
        try (Writer w = new OutputStreamWriter(new FileOutputStream(outFile), StandardCharsets.UTF_8)) {
            w.write(sw.toString());
        }
    }
}
