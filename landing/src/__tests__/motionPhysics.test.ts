import { describe, expect, it } from "vitest";
import {
  createSpringSpec,
  resolveMotionScheme,
} from "../domain/services/motionPhysics";

describe("motionPhysics", () => {
  it("computes damping coefficient c = 2 * zeta * sqrt(k) accurately", () => {
    const fastExpressive = createSpringSpec(0.6, 800);
    expect(fastExpressive.damping).toBeCloseTo(33.94, 2);

    const fastEffects = createSpringSpec(1.0, 3800);
    expect(fastEffects.damping).toBeCloseTo(123.29, 2);
  });

  it("matches official Google Material 3 Expressive MotionScheme parameters", () => {
    const expressive = resolveMotionScheme("expressive");
    expect(expressive.fastSpatial.dampingRatio).toBe(0.6);
    expect(expressive.fastSpatial.stiffness).toBe(800);
    expect(expressive.defaultSpatial.dampingRatio).toBe(0.8);
    expect(expressive.defaultSpatial.stiffness).toBe(380);
    expect(expressive.slowSpatial.dampingRatio).toBe(0.8);
    expect(expressive.slowSpatial.stiffness).toBe(200);
    expect(expressive.fastEffects.dampingRatio).toBe(1.0);
    expect(expressive.defaultEffects.dampingRatio).toBe(1.0);
  });

  it("matches official Google Material 3 Standard MotionScheme parameters", () => {
    const standard = resolveMotionScheme("standard");
    expect(standard.fastSpatial.dampingRatio).toBe(0.9);
    expect(standard.fastSpatial.stiffness).toBe(1400);
    expect(standard.defaultSpatial.dampingRatio).toBe(0.9);
    expect(standard.defaultSpatial.stiffness).toBe(700);
    expect(standard.slowSpatial.dampingRatio).toBe(0.9);
    expect(standard.slowSpatial.stiffness).toBe(300);
  });
});
