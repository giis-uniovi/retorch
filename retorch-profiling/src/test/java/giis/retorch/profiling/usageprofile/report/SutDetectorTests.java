/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
package giis.retorch.profiling.usageprofile.report;

import giis.retorch.profiling.usageprofile.dto.report.SutInfoDTO;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.HashMap;
import java.util.Map;

import static org.junit.Assert.assertEquals;

public class SutDetectorTests {

    @Rule
    public TemporaryFolder tmp = new TemporaryFolder();

    @Test
    public void testSutAndBranchComeFromTheJenkinsEnvironmentWithoutCredentials() {
        Map<String, String> env = new HashMap<>();
        env.put("GIT_URL", "https://user:secret-token@github.com/giis-uniovi/retorch-st-petclinic.git");
        env.put("BRANCH_NAME", "feature-x");
        SutInfoDTO sut = SutDetector.detect(env, tmp.getRoot().toPath());
        assertEquals("retorch-st-petclinic", sut.name);
        assertEquals("https://github.com/giis-uniovi/retorch-st-petclinic", sut.url);
        assertEquals("feature-x", sut.branch);

        env.clear();
        env.put("GIT_URL", "git@github.com:giis-uniovi/retorch-st-fullteaching.git");
        env.put("GIT_BRANCH", "origin/main");
        sut = SutDetector.detect(env, tmp.getRoot().toPath());
        assertEquals("https://github.com/giis-uniovi/retorch-st-fullteaching", sut.url);
        assertEquals("main", sut.branch);
        env.put("GIT_BRANCH", "develop");
        assertEquals("develop", SutDetector.detect(env, tmp.getRoot().toPath()).branch);
    }

    @Test
    public void testUrlsAreNormalizedToHttpsWithoutCredentialsOrPort() {
        String[][] cases = {
                {"git@github.com:giis/retorch.git", "https://github.com/giis/retorch"},
                {"ssh://git@host.com:2222/org/repo.git/", "https://host.com/org/repo"},
                {"https://user:token@host.com:8443/org/repo.git", "https://host.com/org/repo"},
                {"http://host/org/repo", "https://host/org/repo"},
                {" git://h/x.git ", "https://h/x"}, {"https://host/", "https://host"},
                {"https:///x", "https:///x"}, // without host: only the scheme is checked
                {"ftp://host/x", ""}, {"file:///x", ""}, {"git@host:", ""}, {"user@host", ""}, {"", ""}, {null, ""}};
        for (String[] url : cases) {
            assertEquals(url[0], url[1], SutDetector.normalizeUrl(url[0]));
        }
    }

    @Test
    public void testSutAndBranchComeFromTheWorkspaceGitFilesWhenThereIsNoEnvironment() throws IOException {
        File git = tmp.newFolder("ws", ".git");
        Files.write(new File(git, "config").toPath(), ("[core]\n\tbare = false\n[remote \"origin\"]\n\turlAlias = ignored\n\tprune\n"
                + "\turl = ssh://git@github.com:22/giis-uniovi/shop.git\n"
                + "\tfetch = +refs/heads/*:refs/remotes/origin/*\n").getBytes(StandardCharsets.UTF_8));
        Files.write(new File(git, "HEAD").toPath(), "ref: refs/heads/dev\n".getBytes(StandardCharsets.UTF_8));
        SutInfoDTO sut = SutDetector.detect(new HashMap<String, String>(), git.getParentFile().toPath());
        assertEquals("shop", sut.name);
        assertEquals("https://github.com/giis-uniovi/shop", sut.url);
        assertEquals("dev", sut.branch);
        // a detached HEAD has no branch
        Files.write(new File(git, "HEAD").toPath(), "3f2a1b\n".getBytes(StandardCharsets.UTF_8));
        assertEquals("", SutDetector.detect(new HashMap<String, String>(), git.getParentFile().toPath()).branch);
        // unknown values are empty, never null
        SutInfoDTO none = SutDetector.detect(new HashMap<String, String>(), tmp.newFolder("empty").toPath());
        assertEquals("", none.name + none.url + none.branch);
        SutInfoDTO nulls = new SutInfoDTO(null, null, null);
        assertEquals("", nulls.name + nulls.url + nulls.branch);
    }
}
