package cn.yifang.soundhorn.client;

final class HornFilter {
    enum Effect {
        WHALE(1.65F, 0.90F, 0.64F, 2700),
        ELECTRIC(0.66F, 0.60F, 0.37F, 5800),
        BASS(0.85F, 0.76F, 0.46F, 570),
        BLAST_ROAR(1.55F, 0.88F, 0.59F, 570),
        GARDEN(0.65F, 0.46F, 0.34F, 3100),
        REVERSE(0.45F, 0.39F, 0.42F, 4200);

        final float tailSeconds;
        final float wetGain;
        final float feedback;
        final int dampingHz;

        Effect(float tailSeconds, float wetGain, float feedback, int dampingHz) {
            this.tailSeconds = tailSeconds;
            this.wetGain = wetGain;
            this.feedback = feedback;
            this.dampingHz = dampingHz;
        }
    }

    private final Effect effect;
    private final Reflection[] reflections;
    private final Peak[] equalizer;
    private final float[] previous;
    private final float[] smooth;
    private final float highPassDecay;

    HornFilter(Effect effect, float rate, int channels) {
        this.effect = effect;
        previous = new float[channels];
        smooth = new float[channels];
        highPassDecay = (float) Math.exp(-2 * Math.PI * 440 / rate);
        equalizer = switch (effect) {
            case WHALE -> new Peak[] {new Peak(rate, channels, 2200, 0.38, -9)};
            case BASS, BLAST_ROAR -> new Peak[] {new Peak(rate, channels, 145, 0.65, 17),
                    new Peak(rate, channels, 1600, 0.42, -12)};
            case ELECTRIC -> new Peak[] {new Peak(rate, channels, 1900, 0.65, 10)};
            case GARDEN, REVERSE -> new Peak[0];
        };
        int[] delayMs = switch (effect) {
            case WHALE -> new int[] {132, 167, 211, 257, 313, 359};
            case ELECTRIC -> new int[] {74, 121};
            case BASS -> new int[] {108, 173};
            case BLAST_ROAR -> new int[] {148, 271, 384};
            case GARDEN -> new int[] {35, 61, 91};
            case REVERSE -> new int[] {21, 39, 63};
        };
        float damping = 1 - (float) Math.exp(-2 * Math.PI * effect.dampingHz / rate);
        reflections = new Reflection[delayMs.length];
        for (int i = 0; i < delayMs.length; i++) {
            int frames = Math.max(1, Math.round(rate * delayMs[i] / 1000));
            reflections[i] = new Reflection(frames, channels, effect.feedback, damping);
        }
    }

    short sample(short pcm, int channel) {
        float input = pcm / 32768F;
        for (Peak peak : equalizer) input = peak.next(input, channel);
        float colored = switch (effect) {
            case WHALE -> 0.74F * input;
            case BASS, BLAST_ROAR -> 0.60F * (float) Math.tanh(input * 1.5F);
            case ELECTRIC -> electric(input, channel);
            case GARDEN -> Math.round(9 * (float) Math.tanh(input * 13)) / 18F;
            case REVERSE -> 0.84F * input;
        };
        float firstEcho = reflections[0].next(colored, channel);
        float rest = 0;
        for (int i = 1; i < reflections.length; i++) rest += reflections[i].next(colored, channel);
        float wet = effect == Effect.REVERSE ? (firstEcho + rest) / reflections.length
                : 0.60F * firstEcho + 0.40F * rest / (reflections.length - 1);
        float mixed = colored + effect.wetGain * wet;
        if (Math.abs(mixed) > 0.82F) {
            mixed = Math.copySign(0.82F + 0.17F * (float) Math.tanh((Math.abs(mixed) - 0.82F) / 0.17F), mixed);
        }
        return (short) Math.round(mixed * 32767);
    }

    private float electric(float input, int channel) {
        float highpassed = highPassDecay * (smooth[channel] + input - previous[channel]);
        previous[channel] = input;
        smooth[channel] = highpassed;
        return 0.54F * (float) Math.tanh(highpassed * 3.1F);
    }

    private static final class Reflection {
        private final float[] buffer;
        private final float[] filtered;
        private final float feedback;
        private final float damping;
        private int cursor;

        Reflection(int frames, int channels, float feedback, float damping) {
            buffer = new float[frames * channels];
            filtered = new float[channels];
            this.feedback = feedback;
            this.damping = damping;
        }

        float next(float input, int channel) {
            float reflection = filtered[channel] += damping * (buffer[cursor] - filtered[channel]);
            buffer[cursor] = input + feedback * reflection;
            if (++cursor == buffer.length) cursor = 0;
            return reflection;
        }
    }

    private static final class Peak {
        private final double b0, b1, b2, a1, a2;
        private final double[] z1, z2;

        Peak(float rate, int channels, double frequency, double quality, double gainDb) {
            double omega = 2 * Math.PI * Math.min(frequency, rate * 0.45) / rate;
            double amplitude = Math.pow(10, gainDb / 40);
            double alpha = Math.sin(omega) / (2 * quality);
            double a0 = 1 + alpha / amplitude;
            b0 = (1 + alpha * amplitude) / a0;
            b1 = -2 * Math.cos(omega) / a0;
            b2 = (1 - alpha * amplitude) / a0;
            a1 = b1;
            a2 = (1 - alpha / amplitude) / a0;
            z1 = new double[channels];
            z2 = new double[channels];
        }

        float next(float input, int channel) {
            double output = b0 * input + z1[channel];
            z1[channel] = b1 * input - a1 * output + z2[channel];
            z2[channel] = b2 * input - a2 * output;
            return (float) output;
        }
    }
}
