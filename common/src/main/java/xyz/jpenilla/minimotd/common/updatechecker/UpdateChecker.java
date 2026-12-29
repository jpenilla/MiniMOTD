/*
 * This file is part of MiniMOTD, licensed under the MIT License.
 *
 * Copyright (c) 2020-2025 Jason Penilla
 *
 * Permission is hereby granted, free of charge, to any person obtaining a copy
 * of this software and associated documentation files (the "Software"), to deal
 * in the Software without restriction, including without limitation the rights
 * to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
 * copies of the Software, and to permit persons to whom the Software is
 * furnished to do so, subject to the following conditions:
 *
 * The above copyright notice and this permission notice shall be included in all
 * copies or substantial portions of the Software.
 *
 * THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
 * IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
 * FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
 * AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
 * LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
 * OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
 * SOFTWARE.
 */
package xyz.jpenilla.minimotd.common.updatechecker;

import com.google.gson.Gson;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.URL;
import java.net.http.HttpClient;
import java.time.Duration;
import java.util.jar.Manifest;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;

@NullMarked
public record UpdateChecker(Logger logger, String loader, @Nullable String minecraftVersion) {
  private static final String GITHUB_REPO = "jpenilla/MiniMOTD";
  private static final String MODRINTH_PROJECT = "16vhQOQN";
  static final Duration REQUEST_TIMEOUT = Duration.ofSeconds(10);
  static final int MAX_RESPONSE_SIZE = 2 * 1024 * 1024;
  static final Gson GSON = new Gson();
  static final HttpClient HTTP_CLIENT = HttpClient.newBuilder()
    .connectTimeout(REQUEST_TIMEOUT)
    .followRedirects(HttpClient.Redirect.NORMAL)
    .build();

  public void checkVersion() {
    this.logger.info("Fetching version information...");

    final Manifest manifest = manifest(UpdateChecker.class);
    if (manifest == null) {
      this.logger.warn("Failed to locate manifest, cannot check for updates.");
      return;
    }

    final String currentVersion = manifest.getMainAttributes().getValue("MiniMOTD-Version");
    if (currentVersion.contains("-SNAPSHOT")) {
      new GitHubSnapshotUpdateChecker(
        this.logger,
        GITHUB_REPO,
        currentVersion,
        manifest.getMainAttributes().getValue("MiniMOTD-Commit"),
        manifest.getMainAttributes().getValue("MiniMOTD-Branch")
      ).checkVersion();
    } else {
      new ModrinthUpdateChecker(
        this.logger,
        MODRINTH_PROJECT,
        currentVersion,
        this.loader,
        this.minecraftVersion
      ).checkVersion();
    }
  }

  static String userAgent(final String currentVersion) {
    return "MiniMOTD/%s (https://github.com/jpenilla/MiniMOTD)".formatted(currentVersion);
  }

  private static @Nullable Manifest manifest(final Class<?> clazz) {
    final String classLocation = "/" + clazz.getName().replace(".", "/") + ".class";
    final URL resource = clazz.getResource(classLocation);
    if (resource == null) {
      return null;
    }
    final String classFilePath = resource.toString().replace("\\", "/");
    final String archivePath = classFilePath.substring(0, classFilePath.length() - classLocation.length());
    try (final InputStream stream = URI.create(archivePath + "/META-INF/MANIFEST.MF").toURL().openStream()) {
      return new Manifest(stream);
    } catch (final IOException ex) {
      return null;
    }
  }
}
