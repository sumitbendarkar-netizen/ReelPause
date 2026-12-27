package app.reelpause;

/** Local online logistic residual on top of the frozen synthetic model. */
final class Personal {
  final Plan plan;
  final double[] base;
  final double bias;
  int[] w = new int[5];
  long epoch = -1;
  int count, seen, future;
  double[] pending;
  double probability;

  Personal(Plan p, double[] weights, double b) {
    plan = p;
    base = weights;
    bias = b;
  }

  void reset() {
    epoch = -1;
    count = seen = future = 0;
    w = new int[5];
    pending = null;
  }

  private double[] x() {
    int total = 0;
    for (int v : w) total += v;
    return new double[] {1, Math.min(total / 20., 2), w[4] / 5., (w[4] - w[0]) / 6.};
  }

  private double weight(int i) {
    return plan.num("weight" + i) / 1000000.;
  }

  private void learn(boolean goal) {
    for (int i = 0; i < pending.length; i++) {
      double v = .997 * weight(i) + .045 * ((goal ? 1 : 0) - probability) * pending[i];
      plan.set("weight" + i, Math.round(1000000 * Math.max(-1.5, Math.min(1.5, v))));
    }
    plan.inc("labels", 1);
  }

  void tick(long t, boolean scroll) {
    if (t - epoch > 90000 || t < epoch) reset();
    if (epoch < 0) epoch = t;
    while (t - epoch >= 10000) {
      System.arraycopy(w, 1, w, 0, 4);
      w[4] = count;
      count = 0;
      epoch += 10000;
      seen++;
      if (pending != null && ++future == 3) {
        learn(w[2] > 0 && w[3] > 0 && w[4] > 0 && w[2] + w[3] + w[4] >= 8);
        pending = null;
      }
      if (seen >= 5) {
        double[] f = x();
        double tweak = 0;
        for (int i = 0; i < f.length; i++) tweak += weight(i) * f[i];
        double prior = Forecast.predict(w, base, bias);
        probability = 1 / (1 + Math.exp(-tweak) * (1 - prior) / prior);
        plan.set("risk", Math.round(probability * 100));
        plan.set("riskAt", epoch);
        if (pending == null) {
          pending = f;
          future = 0;
        }
      }
    }
    if (scroll) count = Math.min(10, count + 1);
  }
}
