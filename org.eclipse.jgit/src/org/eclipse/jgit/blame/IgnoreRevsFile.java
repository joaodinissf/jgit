/*
 * Copyright (C) 2026, João Dinis Ferreira <hello@joaof.eu> and others
 *
 * This program and the accompanying materials are made available under the
 * terms of the Eclipse Distribution License v. 1.0 which is available at
 * https://www.eclipse.org/org/documents/edl-v10.php.
 *
 * SPDX-License-Identifier: BSD-3-Clause
 */

package org.eclipse.jgit.blame;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.text.MessageFormat;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.eclipse.jgit.errors.InvalidObjectIdException;
import org.eclipse.jgit.internal.JGitText;
import org.eclipse.jgit.lib.ObjectId;

/**
 * Parses files listing revisions to ignore during blame, such as
 * {@code .git-blame-ignore-revs}, as named by the {@code blame.ignoreRevsFile}
 * configuration option.
 * <p>
 * The file format matches the one used by C git for
 * {@code blame --ignore-revs-file} (and {@code fsck.skipList}): one full
 * object id per line, with blank lines and comment lines starting with
 * {@code '#'} ignored. Abbreviated ids are not permitted.
 *
 * @since 7.8
 */
public final class IgnoreRevsFile {

	private IgnoreRevsFile() {
		// static utility
	}

	/**
	 * Parse a file listing revisions to ignore during blame.
	 *
	 * @param file
	 *            the file to parse.
	 * @return the object ids listed in the file; empty if the file contains
	 *         only blank and comment lines.
	 * @throws java.io.IOException
	 *             the file cannot be read, or an entry is not a full object
	 *             id.
	 */
	public static Set<ObjectId> parse(Path file) throws IOException {
		Set<ObjectId> result = new HashSet<>();
		List<String> lines = Files.readAllLines(file);
		for (int i = 0; i < lines.size(); i++) {
			String line = lines.get(i).trim();
			if (line.isEmpty() || line.charAt(0) == '#') {
				continue;
			}
			try {
				result.add(ObjectId.fromString(line));
			} catch (InvalidObjectIdException e) {
				IOException err = new IOException(MessageFormat.format(
						JGitText.get().invalidIgnoreRevsFileEntry, file,
						Integer.valueOf(i + 1), line));
				err.initCause(e);
				throw err;
			}
		}
		return result;
	}
}
