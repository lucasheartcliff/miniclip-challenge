package com.miniclip.challenge.normalizer.rules;

/**
 * A ready-to-run rule.
 *
 * @param sourcePath path of the field to read
 * @param targetPath path of the field to write
 * @param transformation what to do with the value
 */
record Rule(String sourcePath, String targetPath, Transformation transformation) {}
