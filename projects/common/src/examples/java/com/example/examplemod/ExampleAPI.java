package com.example.examplemod;

import dev.averagewebdev.ccpolyglot.api.CCPolyglotAPI;
import dev.averagewebdev.ccpolyglot.api.component.ComputerComponents;
import dev.averagewebdev.ccpolyglot.api.scripting.Coerced;
import dev.averagewebdev.ccpolyglot.api.scripting.IComputerAPI;
import dev.averagewebdev.ccpolyglot.api.scripting.ScriptFunction;
import dev.averagewebdev.ccpolyglot.api.turtle.ITurtleAccess;
import org.jspecify.annotations.Nullable;

/**
 * An example API that will be available on every turtle. This demonstrates both registering an API, and how to write
 * script-facing functions.
 * <p>
 * This API is not available as a global (as {@link #getNames() returns nothing}), but is instead accessible via
 * {@code require} (see {@link #getModuleName()}).
 *
 * <h2>Example</h2>
 * <pre class="language language-js">{@code
 * const myApi = require("example.my_api");
 * console.log("Turtle is facing " + myApi.getDirection());
 * }</pre>
 */
public class ExampleAPI implements IComputerAPI {
    private final ITurtleAccess turtle;

    public ExampleAPI(ITurtleAccess turtle) {
        this.turtle = turtle;
    }

    public static void register() {
        // @start region=register
        CCPolyglotAPI.registerAPIFactory(computer -> {
            // Read the turtle component.
            var turtle = computer.getComponent(ComputerComponents.TURTLE);
            // If present then add our API.
            return turtle == null ? null : new ExampleAPI(turtle);
        });
        // @end region=register
    }

    @Override
    public String[] getNames() {
        return new String[0];
    }

    @Override
    public @Nullable String getModuleName() {
        return "example.my_api";
    }

    /**
     * A script-facing function that returns the direction the turtle is facing.
     *
     * @return The turtle's direction.
     */
    @ScriptFunction
    public final String getDirection() {
        return turtle.getDirection().getName();
    }

    /**
     * A script-facing function using {@link Coerced}. Unlike a {@link ScriptFunction} taking a raw {@link String}, this will
     * accept any value, and convert it to a string.
     *
     * @param myString The value to write.
     */
    // @start region=coerced
    @ScriptFunction
    public final void writeString(Coerced<String> myString) {
        String contents = myString.value();
        System.out.println("Got " + contents);
    }
    // @end region=coerced
}
