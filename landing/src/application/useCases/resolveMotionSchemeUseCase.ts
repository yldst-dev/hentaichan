import type {
  MotionSchemeId,
  MotionSchemeTokens,
} from "../../domain/entities/motionScheme";
import { resolveMotionScheme } from "../../domain/services/motionPhysics";

export class ResolveMotionSchemeUseCase {
  execute(id: MotionSchemeId): MotionSchemeTokens {
    return resolveMotionScheme(id);
  }
}
