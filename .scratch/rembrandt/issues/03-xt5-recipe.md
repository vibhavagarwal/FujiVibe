# 03: The X-T5 Recipe that goes with MoodPortrait

Not started. The plan from the first thread was "a filter for the app, then a recipe for the camera"; the app look is
done, the Recipe is not. See `CONTEXT.md` (Recipe, Slot) and ADR 0014 for how Recipes are held and written.

A Recipe cannot do the face pool of light (the camera has no vignette or face-relative light), so it complements the
app look; it does not match it. A starting point to tune on the camera:
- Film Simulation: Nostalgic Neg or Classic Chrome, with a warm white balance
- Shadow +3 or +4; Highlight 0 or -1; Color Chrome Effect Strong; Grain Strong / Large
- **Never write Clarity** (the project's standing rule for Recipes)
- Shooting note: underexpose about one stop, use side light and a dark background, which is what supplies the
  chiaroscuro that the app fakes with the pool of light.

Add it to the app's Recipe set (23 recipes today in `app/src/main/assets/recipes.json`; see `RecipeLibrary`) so it
can be written into a Slot over USB like the others.
