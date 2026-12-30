import type {
  MotionSchemeId,
  MotionSchemeTokens,
  SpringPhysicsSpec,
} from "../entities/motionScheme";

export function createSpringSpec(
  dampingRatio: number,
  stiffness: number,
): SpringPhysicsSpec {
  const mass = 1;
  const damping = Number((2 * dampingRatio * Math.sqrt(stiffness * mass)).toFixed(2));
  return {
    dampingRatio,
    stiffness,
    damping,
    mass,
  };
}

const EXPRESSIVE_MOTION_SCHEME: MotionSchemeTokens = {
  id: "expressive",
  label: "Expressive",
  fastSpatial: createSpringSpec(0.6, 800),
  defaultSpatial: createSpringSpec(0.8, 380),
  slowSpatial: createSpringSpec(0.8, 200),
  fastEffects: createSpringSpec(1.0, 3800),
  defaultEffects: createSpringSpec(1.0, 1600),
  slowEffects: createSpringSpec(1.0, 800),
};

const STANDARD_MOTION_SCHEME: MotionSchemeTokens = {
  id: "standard",
  label: "Standard",
  fastSpatial: createSpringSpec(0.9, 1400),
  defaultSpatial: createSpringSpec(0.9, 700),
  slowSpatial: createSpringSpec(0.9, 300),
  fastEffects: createSpringSpec(1.0, 3800),
  defaultEffects: createSpringSpec(1.0, 1600),
  slowEffects: createSpringSpec(1.0, 800),
};

export function resolveMotionScheme(id: MotionSchemeId): MotionSchemeTokens {
  return id === "standard" ? STANDARD_MOTION_SCHEME : EXPRESSIVE_MOTION_SCHEME;
}
