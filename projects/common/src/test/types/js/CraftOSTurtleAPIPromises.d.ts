/** The `internal/craftos_turtle/promises` module: `internal/craftos_turtle` with every function returning a promise instead of blocking. */
interface CraftOSTurtleAPIPromises {
    /** Craft from the inventory as CC's workbench did: the recipe lies in a 3 × 3 window of the inventory, with nothing outside it. */
    craft(limit?: number): Promise<boolean>;
}
declare function require(id: "internal/craftos_turtle/promises"): CraftOSTurtleAPIPromises;
declare module "internal/craftos_turtle/promises" { const craftos_turtlePromises: CraftOSTurtleAPIPromises; export = craftos_turtlePromises; }
