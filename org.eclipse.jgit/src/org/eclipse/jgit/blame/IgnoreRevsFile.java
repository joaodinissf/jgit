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

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.text.MessageFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.eclipse.jgit.errors.InvalidObjectIdException;
import org.eclipse.jgit.internal.JGitText;
import org.eclipse.jgit.lib.ConfigConstants;
import org.eclipse.jgit.lib.ObjectId;
import org.eclipse.jgit.lib.Repository;
import org.eclipse.jgit.util.FS;

/**
 * Parses files listing revisions to ignore during blame, such as
 * {@code .git-blame-ignore-revs}, as named by the {@code blame.ignoreRevsFile}
 * configuration option.
 * <p>
 * The file format matches the one used by C git for
 * {@code blame --ignore-revs-file} (and {@code fsck.skipList}): one full
 * object id per line, with blank lines ignored and {@code '#'} starting a
 * comment that runs to the end of the line. Abbreviated ids are not
 * permitted.
 *
 * @since 7.8
 */
public final class IgnoreRevsFile {

	private IgnoreRevsFile() {
		// static utility
	}

	/**
	 * Collect the revisions to ignore during blame for a repository.
	 * <p>
	 * Files named by the {@code blame.ignoreRevsFile} configuration option
	 * are processed first, then the given files, matching C git's
	 * processing order: revisions accumulate across files, and an empty
	 * file name clears the revisions collected so far, following git's
	 * documented configuration semantics (git's own implementation
	 * currently applies the clearing only to the command line option).
	 * Relative file names are resolved against the working tree root, and
	 * {@code ~/} against the user home directory for all files (command
	 * line git expands {@code ~/} only in configuration values). In a bare repository,
	 * relative file names are resolved against the repository directory;
	 * command line git instead resolves them against its current working
	 * directory.
	 *
	 * @param repo
	 *            repository to read configuration and files from.
	 * @param files
	 *            additional files to process after the configured ones,
	 *            like C git's repeatable {@code --ignore-revs-file}; may
	 *            be empty.
	 * @return mutable set of the collected object ids; empty if nothing is
	 *         ignored.
	 * @throws IgnoreRevsFileException
	 *             a file cannot be read, or an entry is not a full object
	 *             id.
	 */
	public static Set<ObjectId> resolve(Repository repo, List<String> files)
			throws IgnoreRevsFileException {
		Set<ObjectId> ignore = new HashSet<>();
		// Configured files are processed before the explicitly given ones.
		List<String> all = new ArrayList<>(
				Arrays.asList(repo.getConfig().getStringList(
						ConfigConstants.CONFIG_BLAME_SECTION, null,
						ConfigConstants.CONFIG_KEY_IGNORE_REVS_FILE)));
		all.addAll(files);
		for (String value : all) {
			if (value.isEmpty()) {
				ignore.clear();
			} else {
				ignore.addAll(parse(resolvePath(repo, value)));
			}
		}
		return ignore;
	}

	private static Path resolvePath(Repository repo, String fileName) {
		FS fs = repo.getFS();
		if (fileName.startsWith("~/")) { //$NON-NLS-1$
			return fs.resolve(fs.userHome(), fileName.substring(2)).toPath();
		}
		File resolveAgainst = repo.isBare() ? repo.getDirectory()
				: repo.getWorkTree();
		return fs.resolve(resolveAgainst, fileName).toPath();
	}

	/**
	 * Parse a file listing revisions to ignore during blame.
	 *
	 * @param file
	 *            the file to parse.
	 * @return the object ids listed in the file; empty if the file contains
	 *         only blank and comment lines.
	 * @throws IgnoreRevsFileException
	 *             the file cannot be read, or an entry is not a full object
	 *             id.
	 */
	public static Set<ObjectId> parse(Path file)
			throws IgnoreRevsFileException {
		Set<ObjectId> result = new HashSet<>();
		List<String> lines;
		try {
			lines = Files.readAllLines(file);
		} catch (IOException e) {
			throw new IgnoreRevsFileException(MessageFormat.format(
					JGitText.get().cannotReadIgnoreRevsFile, file), e);
		}
		for (int i = 0; i < lines.size(); i++) {
			String line = lines.get(i);
			int comment = line.indexOf('#');
			if (comment >= 0) {
				line = line.substring(0, comment);
			}
			line = line.trim();
			if (line.isEmpty()) {
				continue;
			}
			try {
				result.add(ObjectId.fromString(line));
			} catch (InvalidObjectIdException e) {
				throw new IgnoreRevsFileException(MessageFormat.format(
						JGitText.get().invalidIgnoreRevsFileEntry, file,
						Integer.valueOf(i + 1), line), e);
			}
		}
		return result;
	}
}
