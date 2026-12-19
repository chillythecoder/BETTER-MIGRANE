package org.gradle.wrapper;
import java.io.*;import java.net.*;import java.nio.file.*;import java.util.*;import java.util.zip.*;
public final class GradleWrapperMain {
  public static void main(String[] args) throws Exception {
    Path project=Paths.get("").toAbsolutePath().normalize();
    Path props=project.resolve("gradle/wrapper/gradle-wrapper.properties");
    Properties p=new Properties();try(InputStream in=Files.newInputStream(props)){p.load(in);}
    String dist=p.getProperty("distributionUrl");if(dist==null)throw new IOException("distributionUrl missing");
    dist=dist.replace("\\:",":");String file=dist.substring(dist.lastIndexOf('/')+1);
    String base=System.getenv("GRADLE_USER_HOME");if(base==null||base.isBlank())base=System.getProperty("user.home")+File.separator+".gradle";
    Path install=Paths.get(base,"wrapper","dists",file.replace(".zip", ""),"better-migrane");
    String dirName=file.replace("-bin.zip", "").replace("-all.zip", "");
    Path gradleHome=install.resolve(dirName);Path executable=gradleHome.resolve(isWindows()?"bin/gradle.bat":"bin/gradle");
    if(!Files.exists(executable)){
      Files.createDirectories(install);Path archive=install.resolve(file);
      System.out.println("Downloading Gradle distribution "+dist);
      URLConnection c=new URL(dist).openConnection();c.setConnectTimeout(15000);c.setReadTimeout(60000);
      try(InputStream in=c.getInputStream();OutputStream out=Files.newOutputStream(archive)){in.transferTo(out);}
      try(ZipInputStream zin=new ZipInputStream(new BufferedInputStream(Files.newInputStream(archive)))){
        ZipEntry e;byte[] buf=new byte[65536];while((e=zin.getNextEntry())!=null){Path dest=install.resolve(e.getName()).normalize();if(!dest.startsWith(install))throw new IOException("Invalid zip path");if(e.isDirectory())Files.createDirectories(dest);else{Files.createDirectories(dest.getParent());try(OutputStream out=Files.newOutputStream(dest)){int n;while((n=zin.read(buf))>0)out.write(buf,0,n);}}zin.closeEntry();}
      }
      try{Files.deleteIfExists(archive);}catch(Exception ignored){}
    }
    if(!isWindows()) executable.toFile().setExecutable(true);
    List<String> cmd=new ArrayList<>();if(isWindows()){cmd.add("cmd.exe");cmd.add("/c");}
    cmd.add(executable.toString());cmd.addAll(Arrays.asList(args));
    Process process=new ProcessBuilder(cmd).directory(project.toFile()).inheritIO().start();System.exit(process.waitFor());
  }
  private static boolean isWindows(){return System.getProperty("os.name").toLowerCase(Locale.ROOT).contains("win");}
}
