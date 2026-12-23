package com.junsang.course_backend.global.image;

import java.io.InputStream;

public interface ImageStorage {

    String save(String path, InputStream inputStream);

    String getUrl(String path);

    void delete(String path);
}