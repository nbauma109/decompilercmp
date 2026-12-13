package se.kth.decompiler;

import se.kth.Decompiler;

import java.io.BufferedReader;
import java.io.File;
import java.io.InputStreamReader;
import java.util.concurrent.TimeUnit;

public class Krakatau implements Decompiler {
	private static final long TIMEOUT_SECONDS = 180;

	private File resolveScript() {
		File direct = new File("external/Krakatau/decompile.py");
		if (direct.exists()) {
			return direct;
		}
		File fromSubmodule = new File("../external/Krakatau/decompile.py");
		if (fromSubmodule.exists()) {
			return fromSubmodule;
		}
		return direct;
	}

	private String resolvePython() {
		String env = System.getenv("KRAKATAU_PYTHON");
		if (env != null && !env.isEmpty()) {
			return env;
		}
		return "python2.7";
	}

	@Override
	public boolean decompile(File in, File outDir, String cl, String[] classpath) {
		String path = in.getAbsolutePath().replace(cl + ".class", "");
		File script = resolveScript();
		if (!script.exists()) {
			System.err.println("[Krakatau] decompile.py not found: " + script.getAbsolutePath());
			return false;
		}

		try {
			ProcessBuilder pb = new ProcessBuilder(
					resolvePython(), script.getAbsolutePath(),
					"-out", outDir.getAbsolutePath(),
					"-path", path,
					cl
			);
			pb.redirectErrorStream(true);
			Process p = pb.start();
			try (BufferedReader output = new BufferedReader(new InputStreamReader(p.getInputStream()))) {
				String line;
				while ((line = output.readLine()) != null) {
					System.out.println(line);
				}
			}
			if (!p.waitFor(TIMEOUT_SECONDS, TimeUnit.SECONDS)) {
				p.destroyForcibly();
				return false;
			}
			return p.exitValue() == 0;
		} catch (Exception e) {
			System.err.println("[Krakatau] Failed: " + e.getMessage());
		}
		return false;
	}

	@Override
	public String getName() {
		return "Krakatau";
	}
}
