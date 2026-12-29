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

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonSyntaxException;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;

@NullMarked
record ModrinthUpdateChecker(Logger logger, String project, String currentVersion, String loader, @Nullable String minecraftVersion) {
  public void checkVersion() {
    final List<Release> releases;
    try {
      releases = this.fetchReleases();
    } catch (final IOException e) {
      this.logger.warn("Failed to list releases, cannot check for updates.", e);
      return;
    }

    if (releases.isEmpty()) {
      if (this.minecraftVersion == null) {
        this.logger.warn("No releases found for {}.", this.loader);
      } else {
        this.logger.warn("No releases found for {} on Minecraft {}.", this.loader, this.minecraftVersion);
      }
      return;
    }

    final Release latest = releases.get(0);
    if (latest.version().equals(this.currentVersion)) {
      return;
    }

    int versionsBehind = -1;
    for (int i = 0; i < releases.size(); i++) {
      if (releases.get(i).version().equals(this.currentVersion)) {
        versionsBehind = i;
        break;
      }
    }
    this.logger.info("MiniMOTD is {} version(s) out of date.", versionsBehind == -1 ? "?" : versionsBehind);
    this.logger.info(
      "Download the latest release (v{}) from {}",
      latest.version(),
      "https://modrinth.com/project/%s/versions".formatted(this.project)
    );
  }

  private List<Release> fetchReleases() throws IOException {
    final String loaders = URLEncoder.encode(UpdateChecker.GSON.toJson(List.of(this.loader)), StandardCharsets.UTF_8);
    // null for proxies, and for platforms where one jar supports many Minecraft versions
    final String gameVersions = this.minecraftVersion == null
      ? ""
      : "&game_versions=" + URLEncoder.encode(UpdateChecker.GSON.toJson(List.of(this.minecraftVersion)), StandardCharsets.UTF_8);
    final URI uri = URI.create(
      "https://api.modrinth.com/v2/project/%s/version?loaders=%s%s&include_changelog=false"
        .formatted(this.project, loaders, gameVersions)
    );
    final HttpRequest request = HttpRequest.newBuilder(uri)
      .timeout(UpdateChecker.REQUEST_TIMEOUT)
      .header("Accept", "application/json")
      .header("User-Agent", UpdateChecker.userAgent(this.currentVersion))
      .GET()
      .build();

    final HttpResponse<InputStream> response;
    try {
      response = UpdateChecker.HTTP_CLIENT.send(request, HttpResponse.BodyHandlers.ofInputStream());
    } catch (final InterruptedException e) {
      Thread.currentThread().interrupt();
      throw new IOException("Interrupted while fetching releases from Modrinth", e);
    }

    final byte[] responseBytes;
    try (InputStream body = response.body()) {
      if (response.statusCode() != HttpURLConnection.HTTP_OK) {
        throw new IOException("Modrinth returned HTTP " + response.statusCode());
      }
      responseBytes = body.readNBytes(UpdateChecker.MAX_RESPONSE_SIZE + 1);
    }
    if (responseBytes.length > UpdateChecker.MAX_RESPONSE_SIZE) {
      throw new IOException("Modrinth response exceeded maximum size of " + UpdateChecker.MAX_RESPONSE_SIZE + " bytes");
    }

    final JsonArray result;
    try {
      result = UpdateChecker.GSON.fromJson(new String(responseBytes, StandardCharsets.UTF_8), JsonArray.class);
    } catch (final JsonSyntaxException e) {
      throw new IOException("Invalid response from Modrinth", e);
    }

    final Map<String, Release> releasesByVersion = new HashMap<>();
    try {
      for (final JsonElement element : result) {
        final JsonObject releaseJson = element.getAsJsonObject();
        if (!releaseJson.get("version_type").getAsString().equals("release")) {
          continue;
        }
        final Release release = new Release(
          releaseJson.get("version_number").getAsString(),
          Instant.parse(releaseJson.get("date_published").getAsString())
        );
        releasesByVersion.merge(
          release.version(),
          release,
          (existing, replacement) -> existing.published().isAfter(replacement.published()) ? existing : replacement
        );
      }
    } catch (final RuntimeException e) {
      throw new IOException("Invalid response from Modrinth", e);
    }

    final List<Release> releases = new ArrayList<>(releasesByVersion.values());
    releases.sort(Comparator.comparing(Release::published).reversed());
    return releases;
  }

  private record Release(String version, Instant published) {
  }
}
