package com.campus.lostfound.controller;

import com.campus.lostfound.common.R;
import com.campus.lostfound.service.FileService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.HashMap;
import java.util.Map;

/**
 * 文件上传接口（物品图片）
 */
@RestController
@RequestMapping("/api/file")
@RequiredArgsConstructor
public class FileController {

    private final FileService fileService;

    @PostMapping("/upload")
    public R<Map<String, String>> upload(@RequestParam("file") MultipartFile file) {
        String path = fileService.uploadImage(file);
        Map<String, String> data = new HashMap<>();
        data.put("path", path);
        data.put("url", path);
        return R.ok("上传成功", data);
    }
}
