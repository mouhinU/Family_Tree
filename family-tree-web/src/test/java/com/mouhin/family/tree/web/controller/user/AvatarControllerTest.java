package com.mouhin.family.tree.web.controller.user;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.test.util.ReflectionTestUtils;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * 头像读取控制器单元测试。
 *
 * @author Family-Tree
 * @date 2026-12-04
 */
class AvatarControllerTest {

    @TempDir
    Path root;

    private AvatarController avatarController;

    @BeforeEach
    void setUp() {
        avatarController = new AvatarController();
        ReflectionTestUtils.setField(avatarController, "avatarDir", root.resolve("avatars").toString());
    }

    @Test
    void getAvatarServesFileInsideAvatarDirAsBytes() throws IOException {
        Path avatarDir = Files.createDirectories(root.resolve("avatars"));
        byte[] png = new byte[] {(byte) 0x89, 'P', 'N', 'G'};
        Files.write(avatarDir.resolve("7.png"), png);

        ResponseEntity<byte[]> response = avatarController.getAvatar("7.png");

        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertArrayEquals(png, response.getBody());
        assertEquals("image/png", response.getHeaders().getContentType().toString());
    }

    /**
     * 逃逸头像目录的请求仍返 400，仅正文由纯文本改为空体：返回类型收紧为
     * {@code ResponseEntity<byte[]>} 后无法再承载 {@code String} 正文。
     */
    @Test
    void getAvatarRejectsPathOutsideAvatarDir() throws IOException {
        Files.createDirectories(root.resolve("avatars"));
        Files.write(root.resolve("outside.png"), new byte[] {1});

        ResponseEntity<byte[]> response = avatarController.getAvatar("../outside.png");

        assertEquals(HttpStatus.BAD_REQUEST, response.getStatusCode());
        assertNull(response.getBody());
    }
}
