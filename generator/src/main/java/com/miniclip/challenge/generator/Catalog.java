package com.miniclip.challenge.generator;

import java.math.BigDecimal;
import java.util.List;

/** Fixed data the simulation draws from. */
final class Catalog {

  /** A purchasable product. */
  record Product(String id, BigDecimal price) {}

  static final List<Product> PRODUCTS =
      List.of(
          new Product("coins-100", new BigDecimal("0.99")),
          new Product("coins-500", new BigDecimal("4.99")),
          new Product("coins-1200", new BigDecimal("9.99")),
          new Product("cue-pro", new BigDecimal("14.99")),
          new Product("vip-month", new BigDecimal("19.99")));

  static final List<String> DEVICES =
      List.of("pixel-8", "galaxy-s24", "iphone-15", "iphone-13", "redmi-note-12");

  private Catalog() {}
}
