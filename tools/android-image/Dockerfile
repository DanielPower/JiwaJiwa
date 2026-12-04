# jwj-android: builds the app and runs an emulator for it. See "Docker image"
# in the root README.
FROM eclipse-temurin:17-jdk-jammy
ENV ANDROID_HOME=/opt/android-sdk ANDROID_SDK_ROOT=/opt/android-sdk
ENV PATH=$PATH:/opt/android-sdk/cmdline-tools/latest/bin:/opt/android-sdk/platform-tools:/opt/android-sdk/emulator
RUN apt-get update && apt-get install -y --no-install-recommends \
      unzip curl python3 git libpulse0 libgl1 libnss3 libxcomposite1 libxcursor1 libxi6 \
      libxtst6 libasound2 libxdamage1 libxrandr2 libxkbfile1 libdbus-1-3 libx11-xcb1 \
      fonts-noto-cjk && rm -rf /var/lib/apt/lists/*
RUN mkdir -p $ANDROID_HOME/cmdline-tools && cd /tmp && \
    curl -fsSLo tools.zip https://dl.google.com/android/repository/commandlinetools-linux-11076708_latest.zip && \
    unzip -q tools.zip && mv cmdline-tools $ANDROID_HOME/cmdline-tools/latest && rm tools.zip
# Every package a build needs must be listed: builds run as an ordinary user, who
# can't write to the SDK, so Gradle can't install a missing one. build-tools 35.0.0
# is the Android Gradle plugin's default (8.11); platforms;android-36 is compileSdk.
RUN yes | sdkmanager --licenses >/dev/null && \
    sdkmanager "platform-tools" "platforms;android-36" "build-tools;35.0.0" "build-tools;36.0.0" \
      "emulator" "system-images;android-35;google_apis;x86_64"
RUN echo no | avdmanager create avd -n test -k "system-images;android-35;google_apis;x86_64" -d pixel_7
WORKDIR /work
