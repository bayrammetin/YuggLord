import javax.sound.sampled.AudioFileFormat;
import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioInputStream;
import javax.sound.sampled.AudioSystem;
import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;
import java.util.Random;

/**
 * Procedural dark-fantasy ambient loop & SFX generator for Yugg Lord (Phase 4.3).
 * Produces lightweight 22050 Hz 16-bit mono PCM WAV files under assets/sound/
 * without overwriting the existing 6 WAV files (tap, stone, offering, ascent,
 * intro_drums, intro_melody).
 *
 * Run from project root: java tools/SoundBank.java
 */
final class SoundBank {
    private static final int RATE = 22050;
    private static final double TAU = Math.PI * 2.0;
    private static final String OUT_DIR = "assets/sound/";

    public static void main(String[] args) throws IOException {
        new File(OUT_DIR).mkdirs();
        writeWav("ambient_mountain", generateAmbientMountain());
        writeWav("pickaxe", generatePickaxe());
        writeWav("build", generateBuild());
        writeWav("foundry", generateFoundry());
        writeWav("minecart", generateMinecart());
        writeWav("hazard", generateHazard());
        writeWav("panic", generatePanic());
        System.out.println("SoundBank: 7 WAV dosyası üretildi.");
    }

    /** 10.0s seamless dark mountain wind + subterranean D1/A1/D2 drone loop. */
    private static double[] generateAmbientMountain() {
        int loopLen = RATE * 10;
        int overlap = (int) (RATE * 0.8);
        int total = loopLen + overlap;
        double[] raw = new double[total];
        Random rng = new Random(4301L);

        // Two-stage low-pass state for wind gusts & cavern whistle resonance
        double lp1 = 0.0, lp2 = 0.0;
        double bpLow = 0.0, bpBand = 0.0;

        // Exact integer cycles over 10.0s for seamless harmonic wrapping
        double fD1 = 36.7;  // 367 cycles / 10s
        double fA1 = 55.0;  // 550 cycles / 10s
        double fD2 = 73.4;  // 734 cycles / 10s

        for (int i = 0; i < total; i++) {
            double t = (double) i / RATE;
            double loopPhase = (t / 10.0) * TAU;

            // Slow integer-cycle swells for deep drone
            double swell1 = 0.68 + 0.32 * Math.sin(loopPhase * 1.0 - 0.6);
            double swell2 = 0.55 + 0.45 * Math.sin(loopPhase * 2.0 + 0.9);
            double drone =
                    0.40 * swell1 * Math.sin(TAU * fD1 * t)
                    + 0.28 * swell2 * Math.sin(TAU * fA1 * t + 0.4)
                    + 0.16 * (0.6 + 0.4 * Math.sin(loopPhase * 3.0)) * Math.sin(TAU * fD2 * t + 1.1)
                    + 0.06 * swell1 * Math.sin(TAU * (fD1 * 3.0) * t);

            // Filtered noise mountain wind with sweeping cutoff (~140..420 Hz)
            double white = rng.nextDouble() * 2.0 - 1.0;
            double gust = 0.5 + 0.5 * Math.sin(loopPhase * 2.0 + 0.35 * Math.sin(loopPhase * 5.0));
            double gustSlow = 0.5 + 0.5 * Math.sin(loopPhase * 1.0 + 1.8);
            double cutoff = 140.0 + 280.0 * (0.6 * gust + 0.4 * gustSlow);
            double alpha = Math.min(0.45, TAU * cutoff / RATE);
            lp1 += alpha * (white - lp1);
            lp2 += alpha * (lp1 - lp2);
            double wind = lp2 * (0.72 + 0.65 * gust);

            // Very soft hollow cavern whistling resonance (~220..293 Hz)
            double whistleFreq = 220.0 + 73.0 * (0.5 + 0.5 * Math.sin(loopPhase * 1.0 - 1.2));
            double f = 2.0 * Math.sin(Math.PI * whistleFreq / RATE);
            double q = 0.14;
            double high = white - bpLow - q * bpBand;
            bpBand += f * high;
            bpLow += f * bpBand;
            double whistle = bpBand * 0.11 * (0.35 + 0.65 * gust);

            raw[i] = drone * 0.46 + wind * 0.62 + whistle;
        }

        // Crossfade tail overlap into start with equal-power window for zero click
        double[] out = new double[loopLen];
        System.arraycopy(raw, 0, out, 0, loopLen);
        for (int i = 0; i < overlap; i++) {
            double u = (double) i / (overlap - 1);
            double fadeIn = Math.sin(u * Math.PI * 0.5);
            double fadeOut = Math.cos(u * Math.PI * 0.5);
            out[i] = raw[i] * fadeIn + raw[loopLen + i] * fadeOut;
        }

        normalizePeak(out, 0.55);
        return out;
    }

    /** 0.24s crisp pickaxe-on-stone strike. */
    private static double[] generatePickaxe() {
        int samples = (int) (RATE * 0.24);
        double[] out = new double[samples];
        Random rng = new Random(4302L);
        double hpPrev = 0.0, lp = 0.0;

        for (int i = 0; i < samples; i++) {
            double t = (double) i / RATE;
            double white = rng.nextDouble() * 2.0 - 1.0;

            // Crisp rocky transient
            double hp = white - hpPrev * 0.82;
            hpPrev = white;
            double transientEnv = Math.exp(-t * 58.0);

            // Metallic clang partials (fast decay)
            double clangEnv = Math.min(1.0, t * 900.0) * Math.exp(-t * 28.0);
            double clang =
                    0.50 * Math.sin(TAU * 1480.0 * t)
                    + 0.34 * Math.sin(TAU * 2190.0 * t + 0.3)
                    + 0.20 * Math.sin(TAU * 3120.0 * t + 0.8);

            // Short rocky thump (150 Hz -> 85 Hz pitch drop)
            double thumpFreq = 85.0 + 65.0 * Math.exp(-t * 32.0);
            double thump = Math.sin(TAU * thumpFreq * t) * Math.exp(-t * 26.0);

            // Grit debris decay
            lp += 0.22 * (white - lp);
            double grit = lp * Math.exp(-t * 18.0);

            out[i] = 0.52 * clang * clangEnv
                    + 0.36 * hp * transientEnv
                    + 0.34 * thump
                    + 0.18 * grit;
        }
        normalizePeak(out, 0.78);
        return out;
    }

    /** 0.38s masonry/construction double-hit hammer & stone-setting cadence. */
    private static double[] generateBuild() {
        int samples = (int) (RATE * 0.38);
        double[] out = new double[samples];
        Random rng = new Random(4303L);
        double lp = 0.0;

        double[] hitTimes = {0.0, 0.14};
        double[] hitPitch = {138.0, 112.0};
        double[] hitGain = {0.82, 1.0};

        for (int i = 0; i < samples; i++) {
            double t = (double) i / RATE;
            double white = rng.nextDouble() * 2.0 - 1.0;
            lp += 0.18 * (white - lp);

            double sig = 0.0;
            for (int h = 0; h < hitTimes.length; h++) {
                double lt = t - hitTimes[h];
                if (lt < 0.0) continue;
                double attack = Math.min(1.0, lt * 600.0);
                double f = hitPitch[h] * (0.68 + 0.32 * Math.exp(-lt * 26.0));
                double thud = Math.sin(TAU * f * lt) * Math.exp(-lt * 19.0);
                double knock = (Math.sin(TAU * 430.0 * lt) + 0.45 * Math.sin(TAU * 690.0 * lt))
                        * Math.exp(-lt * 34.0);
                double scrape = (white - lp) * Math.exp(-lt * 40.0);
                sig += hitGain[h] * attack * (0.62 * thud + 0.28 * knock + 0.26 * scrape);
            }
            out[i] = sig;
        }
        normalizePeak(out, 0.76);
        return out;
    }

    /** 0.48s forge anvil ring + pressurized furnace flame/steam hiss burst. */
    private static double[] generateFoundry() {
        int samples = (int) (RATE * 0.48);
        double[] out = new double[samples];
        Random rng = new Random(4304L);
        double lp = 0.0, hpPrev = 0.0;

        for (int i = 0; i < samples; i++) {
            double t = (double) i / RATE;
            double white = rng.nextDouble() * 2.0 - 1.0;

            // Resonant forge anvil ring
            double anvilEnv = Math.min(1.0, t * 750.0) * Math.exp(-t * 8.2);
            double anvil =
                    0.50 * Math.sin(TAU * 587.0 * t)
                    + 0.36 * Math.sin(TAU * 885.0 * t + 0.2)
                    + 0.24 * Math.sin(TAU * 1340.0 * t + 0.7)
                    + 0.14 * Math.sin(TAU * 2060.0 * t + 1.1);

            // Pressurized furnace steam/flame hiss (bandpass noise)
            lp += 0.34 * (white - lp);
            double bp = lp - hpPrev * 0.78;
            hpPrev = lp;
            double hissEnv = Math.min(1.0, t * 18.0) * Math.exp(-t * 5.6);

            // Warm strike bass
            double bass = Math.sin(TAU * 115.0 * t) * Math.exp(-t * 20.0);

            out[i] = 0.56 * anvil * anvilEnv + 0.48 * bp * hissEnv + 0.24 * bass;
        }
        normalizePeak(out, 0.74);
        return out;
    }

    /** 0.52s iron minecart rolling over rail joints with clack-clack cadence. */
    private static double[] generateMinecart() {
        int samples = (int) (RATE * 0.52);
        double[] out = new double[samples];
        Random rng = new Random(4305L);
        double lp = 0.0, hpPrev = 0.0;
        double[] clacks = {0.05, 0.17, 0.34};
        double[] clackGain = {0.95, 0.76, 0.88};

        for (int i = 0; i < samples; i++) {
            double t = (double) i / RATE;
            double white = rng.nextDouble() * 2.0 - 1.0;

            // Smooth fade in/out envelope for rolling rumble
            double rollEnv = Math.min(1.0, t * 16.0) * Math.min(1.0, (0.52 - t) * 8.0);
            lp += 0.12 * (white - lp);
            double rumble = lp * 0.52 * rollEnv;
            double rattle = (0.18 * Math.sin(TAU * 180.0 * t) + 0.11 * Math.sin(TAU * 340.0 * t + 0.6))
                    * (0.65 + 0.35 * Math.sin(TAU * 14.0 * t)) * rollEnv;

            // Rhythmic steel joint clacks
            double hp = white - hpPrev * 0.80;
            hpPrev = white;
            double clackSig = 0.0;
            for (int c = 0; c < clacks.length; c++) {
                double lt = t - clacks[c];
                if (lt < 0.0 || lt > 0.09) continue;
                double env = Math.min(1.0, lt * 900.0) * Math.exp(-lt * 46.0);
                double metal = 0.55 * Math.sin(TAU * 760.0 * lt)
                        + 0.35 * Math.sin(TAU * 1290.0 * lt)
                        + 0.45 * hp;
                clackSig += clackGain[c] * env * metal;
            }

            out[i] = rumble + rattle + 0.65 * clackSig;
        }
        normalizePeak(out, 0.72);
        return out;
    }

    /** 0.75s mine hazard / cave-in rockfall rumble + ominous minor-second horn beat. */
    private static double[] generateHazard() {
        int samples = (int) (RATE * 0.75);
        double[] out = new double[samples];
        Random rng = new Random(4306L);
        double lp1 = 0.0, lp2 = 0.0;
        double phaseSub = 0.0;

        for (int i = 0; i < samples; i++) {
            double t = (double) i / RATE;
            double white = rng.nextDouble() * 2.0 - 1.0;

            // Heavy low-passed rockfall noise
            double rockEnv = Math.min(1.0, t * 24.0) * Math.exp(-t * 2.8);
            double cutoff = 0.14 + 0.14 * Math.exp(-t * 4.0);
            lp1 += cutoff * (white - lp1);
            lp2 += cutoff * (lp1 - lp2);
            double rockfall = lp2 * 1.35 * rockEnv;

            // Descending sub-bass rumble (92 Hz -> 38 Hz)
            double subFreq = 38.0 + 54.0 * Math.exp(-t * 3.1);
            phaseSub += TAU * subFreq / RATE;
            double sub = Math.sin(phaseSub) * Math.min(1.0, t * 40.0) * Math.exp(-t * 2.5);

            // Ominous dark warning horn beat (155 Hz + 164 Hz minor-second dissonance)
            double hornEnv = Math.min(1.0, t * 14.0) * Math.exp(-t * 3.2);
            double h1 = Math.sin(TAU * 155.0 * t) + 0.40 * Math.sin(TAU * 310.0 * t);
            double h2 = Math.sin(TAU * 164.0 * t) + 0.35 * Math.sin(TAU * 328.0 * t);
            double horn = (h1 + h2) * 0.24 * hornEnv;

            out[i] = 0.56 * rockfall + 0.52 * sub + horn;
        }
        normalizePeak(out, 0.80);
        return out;
    }

    /** 0.55s riot/panic alert: dissonant tritone horn stab + double drum pulse + clamor. */
    private static double[] generatePanic() {
        int samples = (int) (RATE * 0.55);
        double[] out = new double[samples];
        Random rng = new Random(4307L);
        double lp = 0.0, hpPrev = 0.0;

        for (int i = 0; i < samples; i++) {
            double t = (double) i / RATE;
            double white = rng.nextDouble() * 2.0 - 1.0;

            // Tense tritone warning horn stab (220 Hz + 311 Hz)
            double hornEnv = Math.min(1.0, t * 28.0) * Math.exp(-t * 4.4);
            double horn = (
                    0.50 * Math.sin(TAU * 220.0 * t)
                    + 0.25 * Math.sin(TAU * 440.0 * t)
                    + 0.46 * Math.sin(TAU * 311.0 * t)
                    + 0.20 * Math.sin(TAU * 622.0 * t)
            ) * hornEnv;

            // Urgent double drum pulse at t=0.00s and t=0.16s
            double drum = 0.0;
            for (double dt : new double[]{0.0, 0.16}) {
                double lt = t - dt;
                if (lt < 0.0) continue;
                double df = 68.0 + 52.0 * Math.exp(-lt * 28.0);
                drum += Math.sin(TAU * df * lt) * Math.min(1.0, lt * 500.0) * Math.exp(-lt * 16.0);
            }

            // Brief muffled clamor burst
            lp += 0.26 * (white - lp);
            double bp = lp - hpPrev * 0.65;
            hpPrev = lp;
            double clamor = bp * Math.min(1.0, t * 14.0) * Math.exp(-t * 4.8);

            out[i] = 0.48 * horn + 0.50 * drum + 0.34 * clamor;
        }
        normalizePeak(out, 0.78);
        return out;
    }

    private static void normalizePeak(double[] samples, double targetPeak) {
        double max = 1e-6;
        for (double s : samples) {
            double a = Math.abs(s);
            if (a > max) max = a;
        }
        double scale = targetPeak / max;
        for (int i = 0; i < samples.length; i++) {
            samples[i] = Math.max(-0.98, Math.min(0.98, samples[i] * scale));
        }
    }

    private static void writeWav(String name, double[] samples) throws IOException {
        byte[] data = new byte[samples.length * 2];
        for (int i = 0; i < samples.length; i++) {
            int v = (int) Math.round(samples[i] * 32767.0);
            if (v > 32767) v = 32767;
            if (v < -32768) v = -32768;
            data[2 * i] = (byte) (v & 0xFF);
            data[2 * i + 1] = (byte) ((v >>> 8) & 0xFF);
        }
        AudioFormat fmt = new AudioFormat(RATE, 16, 1, true, false);
        try (var stream = new AudioInputStream(new ByteArrayInputStream(data), fmt, samples.length)) {
            AudioSystem.write(stream, AudioFileFormat.Type.WAVE, new File(OUT_DIR + name + ".wav"));
        }
    }
}
