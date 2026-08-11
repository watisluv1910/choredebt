{ pkgs ? import <nixpkgs> {} }:

pkgs.mkShell {
  buildInputs = [
    pkgs.jdk21
    pkgs.gradle  # This will give you the latest Gradle version available
  ];

  shellHook = ''
    export JAVA_HOME=${pkgs.jdk21.home}
    echo "Java 21 environment loaded"
    java -version

    read -p "Start gradle? [y,N] " -n 1 -r
    if [[ $REPLY =~ ^[Yy]$ ]]; then
        gradle compileKotlin
    fi

  '';
}
