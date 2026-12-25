package com.faizan.fileforge;

interface IPrivilegedFsService {
    void destroy() = 16777114;

    String listDir(String path);
    String statPath(String path);
    String readTextFile(String path, int maxBytes);
    boolean writeTextFile(String path, String content);
    boolean mkdirs(String path);
    boolean createNewFile(String path);
    boolean deletePath(String path);
    boolean renamePath(String fromPath, String toPath);
    boolean copyPath(String fromPath, String toPath);
    boolean chmodPath(String path, String mode);
    String execCommand(String command, String cwd);
}
