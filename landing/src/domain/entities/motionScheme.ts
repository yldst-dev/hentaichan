export type MotionSchemeId = "expressive" | "standard";

export interface SpringPhysicsSpec {
  readonly dampingRatio: number;
  readonly stiffness: number;
  readonly damping: number;
  readonly mass: number;
}

export interface MotionSchemeTokens {
  readonly id: MotionSchemeId;
  readonly label: string;
  readonly fastSpatial: SpringPhysicsSpec;
  readonly defaultSpatial: SpringPhysicsSpec;
  readonly slowSpatial: SpringPhysicsSpec;
  readonly fastEffects: SpringPhysicsSpec;
  readonly defaultEffects: SpringPhysicsSpec;
  readonly slowEffects: SpringPhysicsSpec;
}

export interface MotionSchemeOption {
  readonly id: MotionSchemeId;
  readonly label: string;
  readonly description: string;
}
