package se.kth.decompiler;

import se.kth.Decompiler;

import java.io.BufferedReader;
import java.io.File;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * Invokes an isolated decompiler runner JAR in a separate JVM process to avoid
 * classpath collisions between upstream decompilers and their forks.
 */
public class ExternalJarDecompiler implements Decompiler {
	private static final long TIMEOUT_SECONDS = 180;

	private final String name;
	private final String runnerJarRelativePath;

	public ExternalJarDecompiler(String name, String runnerJarRelativePath) {
		this.name = name;
		this.runnerJarRelativePath = runnerJarRelativePath;
	}

	private File resolveRunnerJar() {
		File direct = new File(runnerJarRelativePath);
		if (direct.exists()) {
			return direct;
		}
		File fromSubmodule = new File("..", runnerJarRelativePath);
		if (fromSubmodule.exists()) {
			return fromSubmodule;
		}
		return direct;
	}

	@Override
	public boolean decompile(File in, File outDir, String cl, String[] classpath) {
		File runnerJar = resolveRunnerJar();
		if (!runnerJar.exists()) {
			System.err.println("[" + name + "] Runner JAR not found: " + runnerJar.getAbsolutePath());
			return false;
		}

		String javaBin = System.getenv("DECOMPILER_JAVA");
		if (javaBin == null || javaBin.isEmpty()) {
			javaBin = "java";
		}

		List<String> cmd = new ArrayList<>();
		cmd.add(javaBin);
		cmd.add("-jar");
		cmd.add(runnerJar.getAbsolutePath());
		cmd.add(in.getAbsolutePath());
		cmd.add(outDir.getAbsolutePath());
		cmd.add(cl);
		if (classpath != null) {
			for (String cp : classpath) {
				if (cp != null && !cp.isEmpty()) {
					cmd.add(cp);
				}
			}
		}

		try {
			ProcessBuilder pb = new ProcessBuilder(cmd);
			pb.redirectErrorStream(true);
			Process p = pb.start();
			try (BufferedReader reader = new BufferedReader(new InputStreamReader(p.getInputStream()))) {
				String line;
				while ((line = reader.readLine()) != null) {
					System.out.println(line);
				}
			}
			boolean finished = p.waitFor(TIMEOUT_SECONDS, TimeUnit.SECONDS);
			if (!finished) {
				p.destroyForcibly();
				System.err.println("[" + name + "] Timed out after " + TIMEOUT_SECONDS + "s");
				return false;
			}
			return p.exitValue() == 0;
		} catch (Exception e) {
			System.err.println("[" + name + "] Failed: " + e.getMessage());
			return false;
		}
	}

	@Override
	public String getName() {
		return name;
	}
}
