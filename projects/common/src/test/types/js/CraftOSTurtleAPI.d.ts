interface CraftOSTurtleAPI {
    /** Craft from the inventory as CC's workbench did: the recipe lies in a 3 × 3 window of the inventory, with nothing outside it. */
    craft(limit?: number): boolean;
}
/** Meant for ROM library code (`/rom/lib`); programs use the public module around it. */
declare function require(id: "internal/craftos_turtle"): CraftOSTurtleAPI;
declare module "internal/craftos_turtle" { const craftos_turtle: CraftOSTurtleAPI; export = craftos_turtle; }
