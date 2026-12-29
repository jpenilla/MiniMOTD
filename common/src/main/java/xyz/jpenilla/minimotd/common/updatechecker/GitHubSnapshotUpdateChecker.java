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

import com.google.gson.JsonObject;
import com.google.gson.JsonSyntaxException;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import org.jspecify.annotations.NullMarked;
import org.slf4j.Logger;

@NullMarked
record GitHubSnapshotUpdateChecker(Logger logger, String githubRepo, String currentVersion, String gitHash, String branch) {
  public void checkVersion() {
    final Distance result = this.fetchDistance();

    if (result instanceof Distance.Behind behind) {
      this.logger.info("MiniMOTD is {} version(s) behind branch '{}'!", behind.result(), this.branch);
      this.logger.info("Download dev builds from {}", "https://jenkins.jpenilla.xyz/job/MiniMOTD/");
    } else if (result instanceof Distance.Failure failure) {
      this.logger.warn("Error obtaining version information", failure.reason());
    } else if (result instanceof Distance.Ahead) {
      this.logger.info("Commit '{}' is ahead of branch '{}', local build?", this.gitHash, this.branch);
    } else if (result instanceof Distance.Diverged) {
      this.logger.info("Commit '{}' is diverged from branch '{}', local build?", this.gitHash, this.branch);
    } else if (result instanceof Distance.UnknownCommit) {
      this.logger.info("Unknown commit '{}', cannot check for updates.", this.gitHash);
    }
  }

  private Distance fetchDistance() {
    final URI uri = URI.create("https://api.github.com/repos/%s/compare/%s...%s".formatted(this.githubRepo, this.branch, this.gitHash));
    final HttpRequest request = HttpRequest.newBuilder(uri)
      .timeout(UpdateChecker.REQUEST_TIMEOUT)
      .header("Accept", "application/json")
      .header("User-Agent", UpdateChecker.userAgent(this.currentVersion))
      .GET()
      .build();

    final HttpResponse<InputStream> response;
    try {
      response = UpdateChecker.HTTP_CLIENT.send(request, HttpResponse.BodyHandlers.ofInputStream());
    } catch (final IOException e) {
      return new Distance.Failure(e);
    } catch (final InterruptedException e) {
      Thread.currentThread().interrupt();
      return new Distance.Failure(e);
    }

    final byte[] responseBytes;
    try (InputStream body = response.body()) {
      if (response.statusCode() == HttpURLConnection.HTTP_NOT_FOUND) {
        return new Distance.UnknownCommit();
      }
      if (response.statusCode() < 200 || response.statusCode() >= 300) {
        return new Distance.Failure(new IOException("GitHub returned HTTP " + response.statusCode()));
      }
      responseBytes = body.readNBytes(UpdateChecker.MAX_RESPONSE_SIZE + 1);
    } catch (final IOException e) {
      return new Distance.Failure(e);
    }
    if (responseBytes.length > UpdateChecker.MAX_RESPONSE_SIZE) {
      return new Distance.Failure(new IOException("GitHub response exceeded maximum size of " + UpdateChecker.MAX_RESPONSE_SIZE + " bytes"));
    }

    try {
      final JsonObject responseJson = UpdateChecker.GSON.fromJson(new String(responseBytes, StandardCharsets.UTF_8), JsonObject.class);
      final String status = responseJson.get("status").getAsString();
      return switch (status) {
        case "identical" -> new Distance.UpToDate();
        case "behind" -> new Distance.Behind(responseJson.get("behind_by").getAsInt());
        case "ahead" -> new Distance.Ahead();
        case "diverged" -> new Distance.Diverged();
        default -> new Distance.Failure(new IllegalArgumentException("Unknown status: '" + status + "'"));
      };
    } catch (final JsonSyntaxException | NumberFormatException e) {
      return new Distance.Failure(e);
    }
  }

  private sealed interface Distance {
    record Failure(Exception reason) implements Distance {
    }

    record Behind(int result) implements Distance {
    }

    final class UnknownCommit implements Distance {
    }

    final class UpToDate implements Distance {
    }

    final class Ahead implements Distance {
    }

    final class Diverged implements Distance {
    }
  }
}
