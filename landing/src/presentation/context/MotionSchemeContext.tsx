import { createContext, useContext } from "react";
import type { Transition } from "framer-motion";
import type {
  MotionSchemeTokens,
  SpringPhysicsSpec,
} from "../../domain/entities/motionScheme";
import { resolveMotionScheme } from "../../domain/services/motionPhysics";

const defaultScheme = resolveMotionScheme("expressive");

export const MotionSchemeContext = createContext<MotionSchemeTokens>(defaultScheme);

export function useMotionScheme(): MotionSchemeTokens {
  return useContext(MotionSchemeContext);
}

export function toSpringTransition(spec: SpringPhysicsSpec): Transition {
  return {
    type: "spring",
    stiffness: spec.stiffness,
    damping: spec.damping,
    mass: spec.mass,
  };
}
