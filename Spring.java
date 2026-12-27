package dev.tril.render;

/** Critically damped spring: smooth, frame-rate independent, no overshoot. */
public final class Spring {
    public float value, target;
    private float velocity;

    public Spring(float start) { value = target = start; }

    public float update(float dt, float speed) {
        float x = value - target;
        float temp = (velocity + speed * x) * dt;
        float decay = (float) Math.exp(-speed * dt);
        velocity = (velocity - speed * temp) * decay;
        value = target + (x + temp) * decay;
        return value;
    }
}
