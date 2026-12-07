# Newton-style physics plugin for Keyflow

Status: active, incomplete implementation. This document describes the single built-in Newton workspace. It is not a MatterAE module and there is no separate Newton Lite product.

## Puppet parent-follow status (2026-12-07)

Keyflow's native ancestor-chain resolver reads `KR2XxHdAY.VcEHm` as the parent layer ID and walks upward by matching it to each layer's `fzZ6OQ2f` ID. The render-only bridge uses that native parent field, evaluates the parent's Puppet mesh at the requested composition time, and samples the child's displacement within the triangulated mesh. It preserves source transforms and keyframe tracks by modifying only a copied render-transform map.

Nested parent chains are processed parent-first with cycle guards. The child attachment coordinate mapping and local Jacobian response still require device verification under parent translation, rotation and scale.

**Group Puppet remains incomplete.** Keyflow groups are containers backed by `CWUidU` with child layer-ID references. They do not yet expose a true rendered composite mesh to the Puppet evaluator. Group membership is not inferred from another string field; proper support requires a temporary composite that retains child visibility, opacity, masks, transforms and stacking while leaving child layers editable.

