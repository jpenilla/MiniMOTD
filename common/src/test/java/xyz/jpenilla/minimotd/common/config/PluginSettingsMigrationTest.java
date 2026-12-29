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
package xyz.jpenilla.minimotd.common.config;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PluginSettingsMigrationTest {
  @TempDir
  Path dir;

  private PluginSettings loadAndSave(final String content) throws IOException {
    final Path file = this.dir.resolve("plugin_settings.conf");
    Files.writeString(file, content);
    final ConfigLoader<PluginSettings> loader = new ConfigLoader<>(PluginSettings.class, file, options -> options, PluginSettings::migrate);
    final PluginSettings settings = loader.load();
    loader.save(settings);
    return settings;
  }

  private String saved() throws IOException {
    return Files.readString(this.dir.resolve("plugin_settings.conf"));
  }

  @Test
  void movesProxySettings() throws IOException {
    final PluginSettings settings = this.loadAndSave("""
      update-checker=false
      proxy-settings {
        virtual-host-configs { "play.test.com:25565"=custom }
        virtual-host-test-mode=true
      }
      """);
    assertFalse(settings.updateChecker());
    assertTrue(settings.virtualHostSettings().virtualHostTestMode());
    assertEquals("custom", settings.virtualHostSettings().findConfigStringForHost("play.test.com", 25565));
    assertNull(settings.virtualHostSettings().findConfigStringForHost("survival.example.com", 25565));

    assertFalse(this.saved().contains("proxy-settings"));
    assertTrue(this.saved().contains("virtual-host-settings"));

    final PluginSettings reloaded = this.loadAndSave(this.saved());
    assertEquals("custom", reloaded.virtualHostSettings().findConfigStringForHost("play.test.com", 25565));
  }

  @Test
  void keepsNewSettingsWhenBothExist() throws IOException {
    final PluginSettings settings = this.loadAndSave("""
      proxy-settings { virtual-host-configs { "play.test.com:25565"=old } }
      virtual-host-settings { virtual-host-configs { "play.test.com:25565"=new } }
      """);
    assertEquals("new", settings.virtualHostSettings().findConfigStringForHost("play.test.com", 25565));
  }

  @Test
  void createsDefaults() throws IOException {
    final PluginSettings settings = this.loadAndSave("");
    assertEquals("survival", settings.virtualHostSettings().findConfigStringForHost("survival.example.com", 25565));
  }
}
