package com.example.shizuku;

interface IDownloadsShellService {
    String queryAllDownloadsJson();
    long checkFileSize(String path);
    void destroy();
}
