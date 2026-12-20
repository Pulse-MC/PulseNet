# A Linux box for the bench: a JDK, a virtual display with Mesa's software renderers for the client (26.4 wants
# Vulkan or OpenGL and gives up without one), and strace.
# Built and used by run.ps1 in this folder.
FROM eclipse-temurin:25-jdk

RUN apt-get update \
    && apt-get install -y --no-install-recommends \
        xvfb xauth libgl1 libgl1-mesa-dri libglx-mesa0 libegl1 libegl-mesa0 libgles2 \
        mesa-vulkan-drivers libvulkan1 \
        libxrandr2 libxcursor1 libxi6 libxinerama1 libxxf86vm1 libxrender1 libxtst6 libxext6 \
        libopenal1 libfreetype6 libfontconfig1 \
        strace rsync \
    && rm -rf /var/lib/apt/lists/*

ENV LIBGL_ALWAYS_SOFTWARE=1
ENV XDG_RUNTIME_DIR=/tmp/xdg
# The game skips a software Vulkan device unless told otherwise, and its OpenGL path asks for an sRGB display
# format that Xvfb does not have, so this is the only way it gets a window here
ENV JAVA_TOOL_OPTIONS=-Drenderpearl.vulkan.allowcpudevice=true
COPY in-container.sh /usr/local/bin/pulsenet-bench
RUN sed -i 's/\r$//' /usr/local/bin/pulsenet-bench && chmod +x /usr/local/bin/pulsenet-bench
WORKDIR /work
ENTRYPOINT ["pulsenet-bench"]
