// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.client.turtle.look;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.averagewebdev.ccpolyglot.api.turtle.TurtleSide;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.StringRepresentable;

import java.util.Optional;
import java.util.stream.Stream;

/**
 * How an item looks on a turtle, from a resource pack's {@code assets/cc_polyglot/turtle_looks/<namespace>/<path>.json}
 * (#123). Every part is optional; what is missing is drawn the generic way.
 *
 * @param hand The models of the item in the left and right hand.
 * @param back The model of the item worn on the turtle's back.
 * @param body What the item, as a module, draws around the turtle's body.
 */
public record TurtleLook(Optional<Hand> hand, Optional<ResourceLocation> back, Optional<Body> body) {
    /** The look of an item without a file of its own. */
    public static final TurtleLook NONE = new TurtleLook(Optional.empty(), Optional.empty(), Optional.empty());

    public static final Codec<TurtleLook> CODEC = RecordCodecBuilder.create(i -> i.group(
        Hand.CODEC.optionalFieldOf("hand").forGetter(TurtleLook::hand),
        ResourceLocation.CODEC.optionalFieldOf("back").forGetter(TurtleLook::back),
        Body.CODEC.optionalFieldOf("body").forGetter(TurtleLook::body)
    ).apply(i, TurtleLook::new));

    /**
     * This look with a model on the turtle's back.
     *
     * @param model The back model.
     * @return The new look.
     */
    public TurtleLook withBack(ResourceLocation model) {
        return new TurtleLook(hand, Optional.of(model), body);
    }

    /**
     * The models this look names, to be loaded with the others.
     *
     * @return The model ids.
     */
    public Stream<ResourceLocation> models() {
        return Stream.of(
            hand.stream().flatMap(x -> Stream.of(x.left(), x.right())),
            back.stream(),
            body.stream().map(Body::model)
        ).flatMap(x -> x);
    }

    /**
     * The models of an item in the turtle's hands.
     *
     * @param left  The model in the left hand.
     * @param right The model in the right hand.
     */
    public record Hand(ResourceLocation left, ResourceLocation right) {
        public static final Codec<Hand> CODEC = RecordCodecBuilder.create(i -> i.group(
            ResourceLocation.CODEC.fieldOf("left").forGetter(Hand::left),
            ResourceLocation.CODEC.fieldOf("right").forGetter(Hand::right)
        ).apply(i, Hand::new));

        public ResourceLocation model(TurtleSide side) {
            return side == TurtleSide.LEFT ? left : right;
        }
    }

    /**
     * A module that changes the turtle's whole look, such as frames around its body.
     *
     * @param model The model drawn around the body.
     * @param inner What is drawn inside it.
     */
    public record Body(ResourceLocation model, Inner inner) {
        public static final Codec<Body> CODEC = RecordCodecBuilder.create(i -> i.group(
            ResourceLocation.CODEC.fieldOf("model").forGetter(Body::model),
            Inner.CODEC.optionalFieldOf("inner", Inner.ITEM).forGetter(Body::inner)
        ).apply(i, Body::new));
    }

    /** What a {@link Body} look draws inside its model. */
    public enum Inner implements StringRepresentable {
        /** The module's item, through its own renderer. */
        ITEM("item"),
        /** Nothing. */
        NONE("none");

        public static final Codec<Inner> CODEC = StringRepresentable.fromEnum(Inner::values);

        private final String name;

        Inner(String name) {
            this.name = name;
        }

        @Override
        public String getSerializedName() {
            return name;
        }
    }
}
