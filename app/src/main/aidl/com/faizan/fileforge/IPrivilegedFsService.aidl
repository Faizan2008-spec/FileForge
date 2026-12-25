package com.faizan.fileforge;

interface IPrivilegedFsService {
    void destroy() = 16777114;

    String listDir(String path) = 1;
    String statPath(String path) = 2;
    String readTextFile(String path, int maxBytes) = 3;
    boolean writeTextFile(String path, String content) = 4;
    boolean mkdirs(String path) = 5;
    boolean createNewFile(String path) = 6;
    boolean deletePath(String path) = 7;
    boolean renamePath(String fromPath, String toPath) = 8;
    boolean copyPath(String fromPath, String toPath) = 9;
    boolean chmodPath(String path, String mode) = 10;
    String execCommand(String command, String cwd) = 11;
}
