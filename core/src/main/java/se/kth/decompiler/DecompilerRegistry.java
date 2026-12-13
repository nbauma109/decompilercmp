package se.kth.decompiler;

import se.kth.Decompiler;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class DecompilerRegistry {
	public static final Map<String, Decompiler> decompilers = new LinkedHashMap<>();

	public static final Decompiler CFR = new ExternalJarDecompiler("CFR-0.152", "decompilers/cfr/target/runner.jar");
	public static final Decompiler CFR_NBAUMA109 = new ExternalJarDecompiler("CFR-nbauma109", "decompilers/cfr-nbauma109/target/runner.jar");
	public static final Decompiler PROCYON = new ExternalJarDecompiler("Procyon-0.6.0", "decompilers/procyon/target/runner.jar");
	public static final Decompiler PROCYON_NBAUMA109 = new ExternalJarDecompiler("Procyon-nbauma109", "decompilers/procyon-nbauma109/target/runner.jar");
	public static final Decompiler JADX = new ExternalJarDecompiler("JADX", "decompilers/jadx/target/runner.jar");
	public static final Decompiler FERNFLOWER = new ExternalJarDecompiler("Fernflower", "decompilers/fernflower/target/runner.jar");
	public static final Decompiler VINEFLOWER = new ExternalJarDecompiler("Vineflower", "decompilers/vineflower/target/runner.jar");
	public static final Decompiler KRAKATAU = new Krakatau();
	public static final Decompiler JD_CORE_V0 = new ExternalJarDecompiler("JD-Core-v0", "decompilers/jd-core-v0/target/runner.jar");
	public static final Decompiler JD_CORE_V0_NBAUMA109 = new ExternalJarDecompiler("JD-Core-v0-nbauma109", "decompilers/jd-core-v0-nbauma109/target/runner.jar");
	public static final Decompiler JD_CORE_V1 = new ExternalJarDecompiler("JD-Core-1.1.3", "decompilers/jd-core/target/runner.jar");
	public static final Decompiler JD_CORE_V1_NBAUMA109 = new ExternalJarDecompiler("JD-Core-nbauma109", "decompilers/jd-core-nbauma109/target/runner.jar");

	static {
		decompilers.put(CFR.getName(), CFR);
		decompilers.put(CFR_NBAUMA109.getName(), CFR_NBAUMA109);
		decompilers.put(PROCYON.getName(), PROCYON);
		decompilers.put(PROCYON_NBAUMA109.getName(), PROCYON_NBAUMA109);
		decompilers.put(JADX.getName(), JADX);
		decompilers.put(FERNFLOWER.getName(), FERNFLOWER);
		decompilers.put(VINEFLOWER.getName(), VINEFLOWER);
		decompilers.put(KRAKATAU.getName(), KRAKATAU);
		decompilers.put(JD_CORE_V0.getName(), JD_CORE_V0);
		decompilers.put(JD_CORE_V0_NBAUMA109.getName(), JD_CORE_V0_NBAUMA109);
		decompilers.put(JD_CORE_V1.getName(), JD_CORE_V1);
		decompilers.put(JD_CORE_V1_NBAUMA109.getName(), JD_CORE_V1_NBAUMA109);

		List<Decompiler> procyonFirst = Arrays.asList(
				PROCYON,
				PROCYON_NBAUMA109,
				CFR,
				CFR_NBAUMA109,
				FERNFLOWER,
				VINEFLOWER,
				JD_CORE_V1,
				JD_CORE_V1_NBAUMA109,
				JD_CORE_V0,
				JD_CORE_V0_NBAUMA109,
				JADX,
				KRAKATAU
		);

		List<Decompiler> cfrFirst = Arrays.asList(
				CFR,
				CFR_NBAUMA109,
				PROCYON,
				PROCYON_NBAUMA109,
				FERNFLOWER,
				JD_CORE_V1,
				JD_CORE_V1_NBAUMA109,
				JD_CORE_V0,
				JD_CORE_V0_NBAUMA109,
				JADX,
				KRAKATAU
		);

		decompilers.put("Arlecchino", new Arlecchino(procyonFirst));
		decompilers.put("MetaDecompiler", new MetaDecompiler(procyonFirst));
		decompilers.put("Arlecchino-CFR", new Arlecchino(cfrFirst));
		decompilers.put("MetaDecompiler-CFR", new MetaDecompiler(cfrFirst));
		decompilers.put("Exp-MD", new MetaDecompiler(
				Arrays.asList(
						JADX,
						JD_CORE_V1,
						JD_CORE_V0,
						KRAKATAU,
						FERNFLOWER,
						VINEFLOWER,
						CFR,
						PROCYON
				)
		));
	}
}
