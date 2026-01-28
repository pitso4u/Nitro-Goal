# Nitro Goal

**Nitro Goal** is a fast-paced 2D vehicular soccer game for Android. Control your car, boost, drift, and score goals against AI opponents in this physics-based sports game.

## Features

-   **Physics-Based Gameplay**: Realistic 2D physics for cars and the ball, including collisions, friction, and angular damping.
-   **Dynamic Car Control**: reliable controls for acceleration, braking/reversing, and turning.
-   **Boost Mechanic**: Strategic boost system with energy management (drain and regen rates).
-   **AI Opponents**: Challenging AI with adjustable difficulty parameters.
-   **Visual Effects**: Particle systems, dynamic lighting/glow effects, and smooth animations.

## Tech Stack

-   **Language**: Java
-   **Platform**: Android
-   **Graphics**: Canvas API with custom sprite rendering and procedural effects.

## Getting Started

### Prerequisites

-   Android Studio
-   JDK 17 or higher
-   Android SDK

### Installation

1.  Clone the repository:
    ```bash
    git clone https://github.com/pitso4u/nitro-goal.git
    ```
2.  Open the project in **Android Studio**.
3.  Sync Gradle project files.
4.  Run the application on an Android Emulator or physical device.

## Configuration

Game parameters can be tweaked in `app/src/main/java/com/nitrogoal/game/GameConfig.java`. You can adjust:
-   Ball physics (friction, bounce, damping)
-   Car stats (speed, acceleration, turn rate)
-   Boost mechanics (drain/regen rates)
-   AI difficulty settings
