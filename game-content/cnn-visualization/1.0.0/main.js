// Main 3D CNN Visualization Script
// Using Three.js for 3D rendering and Tween.js for animations

// Global variables
let scene, camera, renderer, controls;
let animationId = null;
let animationSpeed = 3;
const ANIMATION_DURATION_SCALE = 0.25; // Scale factor to achieve 10-20s total duration at speed 3
// Adjust this value to fine-tune total animation duration:
// - Increase for longer animations (e.g., 0.3 for 12-24s at speed 3)
// - Decrease for shorter animations (e.g., 0.2 for 8-16s at speed 3)
let currentStep = 0; // 0: idle, 1: extracting, 2: processing, 3: adjusting

// Helper function to calculate animation delay based on speed
function getAnimationDelay(baseDelay) {
    // Calculate speed coefficient: exponential scaling centered at speed 3
    // This provides intuitive speed control:
    // - Speed 1: coefficient 0.25 (4x slower than speed 3)
    // - Speed 2: coefficient 0.5 (2x slower than speed 3)
    // - Speed 3: coefficient 1.0 (baseline)
    // - Speed 4: coefficient 2.0 (2x faster than speed 3)
    // - Speed 5: coefficient 4.0 (4x faster than speed 3)
    const speedCoefficient = Math.pow(2, animationSpeed - 3);

    // Apply duration scaling to achieve target total duration
    // Formula: delay = baseDelay * ANIMATION_DURATION_SCALE / speedCoefficient
    return baseDelay * ANIMATION_DURATION_SCALE / speedCoefficient;
}
let animationObjects = {};
let featureMaps = [];
let poolingMaps = [];
let neurons = [];
let connections = [];
let dataFlows = [];

// Flight control variables
let flyControlsEnabled = false;
let moveForward = false;
let moveBackward = false;
let moveLeft = false;
let moveRight = false;
let moveUp = false;
let moveDown = false;
let velocity = new THREE.Vector3();
let moveSpeed = 10.0;
let mouseSensitivity = 0.0008;
let mouseX = 0;
let mouseY = 0;
let previousMouseX = 0;
let previousMouseY = 0;
let mouseLocked = false;
let lastTime = 0;

// CNN parameters
const CONV_KERNEL_SIZE = 3;
const FEATURE_MAP_SIZE = 6;
const POOLING_MAP_SIZE = 3;
const INPUT_IMAGE_SIZE = 12;

// Animation parameters
const CONV_KERNEL_STEPS_X = 6;  // Number of convolution steps horizontally
const CONV_KERNEL_STEPS_Y = 6;  // Number of convolution steps vertically
const CONV_STEP_DELAY = 300;    // Delay between convolution steps (ms)

// Detailed animation state
let animationState = {
    extracting: {
        currentStep: 0,           // 0: idle, 1: conv1, 2: pool1, 3: conv2, 4: pool2
        convStepX: 0,             // Current convolution X position
        convStepY: 0,             // Current convolution Y position
        convLayer: 0,             // Current convolution layer (0 or 1)
        featureMapFilled: [],     // Which feature map cells are filled
        poolingMapFilled: []      // Which pooling map cells are filled
    },
    processing: {
        currentStep: 0,           // 0: idle, 1: input, 2: merge1, 3: merge2, 4: output
        neuronActivated: []       // Which neurons are activated
    },
    adjusting: {
        currentStep: 0,           // 0: idle, 1: output, 2: hidden, 3: backward
        backwardStep: 0           // Current backward propagation step
    }
};

// Colors
const COLORS = {
    convKernel: 0xf72585,
    featureMap: 0x4361ee,
    poolingMap: 0x4cc9f0,
    neuron: 0xff9e00,
    dataFlow: 0x38b000,
    text: 0xe0e0e0,
    background: 0x0c0c0c,
    grid: 0x2a2a3e,
    redBox: 0xff0000,
    blueBox: 0x0066ff,
    dashedLine: 0x888888
};

// Edge detection parameters
const GRID_SIZE = 28; // 28x28 grid
const SLIDING_WINDOW_SIZE = 3; // 3x3 window
let imageGridData = null; // Store 28x28 grid brightness values
let outputGridData = null; // Store 28x28 output colors
let slidingWindow = null; // 3x3 sliding window object
let inputGrid = null; // 28x28 grid overlay on input image
let outputGrid = null; // 28x28 output grid
let edgeScanState = {
    isScanning: false,
    scanType: 'horizontal', // 'horizontal' or 'vertical'
    currentX: 0,
    currentY: 0,
    scanCompleted: false
};

// New edge detection and pooling visualization state
let edgeDetectionState = {
    isActive: false,
    currentStep: 0, // 0: idle, 1: horizontal scan, 2: move horizontal map,
                   // 3: vertical scan, 4: pooling
    horizontalFeatureMap: {
        data: null,
        grid: null,
        position: { x: -5, y: 0, z: 0 }, // Initial position
        targetPosition: { x: -5, y: 0, z: 10 } // Move in Z direction (depth)
    },
    verticalFeatureMap: {
        data: null,
        grid: null,
        position: { x: -5, y: 0, z: 0 } // At original position
    },
    poolingMaps: [],            // Array of pooling result maps (14x14)
    scanPosition: { x: 0, y: 0 },
    featureMapsGenerated: false,
    poolingCompleted: false
};

// Second convolution and pooling state (after first pooling)
let secondConvState = {
    isActive: false,
    currentStep: 0, // 0: idle, 1: second convolution, 2: second pooling
    inputPoolingMaps: [], // References to the 4 pooling maps from first stage (14x14)
    convMaps: [], // Second convolution results (4 input maps × 3 kernels = 12 maps, 12x12 size)
    poolingMaps: [], // Second pooling results (12 maps, 6x6 size after 2x2 pooling)
    convMapData: [], // Data for convolution maps
    secondPoolingMapData: [], // Data for second pooling maps
    // Animation state
    currentInputMap: 0, // Which input pooling map is being processed (0-3)
    currentKernel: 0, // Which kernel is being applied (0-2, total 3 kernels per input)
    convScanX: 0, // Convolution scan position X (0-11 for 14x14 input with 3x3 kernel)
    convScanY: 0, // Convolution scan position Y
    poolScanX: 0, // Second pooling scan position X (0-5 for 12x12 input with 2x2 pooling)
    poolScanY: 0, // Second pooling scan position Y
    secondPoolingCompleted: false
};

// Configuration flags
let enableSecondConv = true; // Enable second convolution after first pooling

// Initialize the application
function init() {
    // Check if Three.js is loaded
    if (typeof THREE === 'undefined') {
        console.error('Three.js not loaded. Please check if three.min.js is included.');
        alert('Three.js库未加载。请确保three.min.js文件已正确引入。');
        return;
    }

    // Check if TWEEN is loaded
    if (typeof TWEEN === 'undefined') {
        console.warn('Tween.js not loaded. Some animations may not work.');
    }

    // Check WebGL support
    if (!WebGLRenderingContext) {
        console.warn('WebGL not supported. 3D visualization may not work.');
        alert('您的浏览器不支持WebGL，3D可视化可能无法正常工作。');
    }

    // Create Three.js scene
    scene = new THREE.Scene();
    scene.background = new THREE.Color(COLORS.background);

    // Create camera
    camera = new THREE.PerspectiveCamera(75, getCanvasAspectRatio(), 0.1, 1000);
    camera.position.set(0, 15, 35); // Centered on x=0, further back for better view
    camera.lookAt(0, 0, 0);

    // Create renderer
    const canvas = document.getElementById('cnn-canvas');
    renderer = new THREE.WebGLRenderer({ canvas, antialias: true, alpha: true });
    renderer.setSize(canvas.clientWidth, canvas.clientHeight);
    renderer.setPixelRatio(window.devicePixelRatio);
    renderer.shadowMap.enabled = true;
    renderer.shadowMap.type = THREE.PCFSoftShadowMap;

    // Add lights
    addLights();

    // Add grid helper
    addGrid();

    // Initialize controls
    initControls();

    // Create CNN visualization objects
    createInputImage();
    // createConvolutionLayers(); // Removed - replaced with edge detection
    // createPoolingLayers();     // Removed - replaced with edge detection
    createNeuralNetwork();
    createDataFlowArrows();

    // Initialize edge detection system (asynchronous)
    initEdgeDetection();

    // Initialize UI event listeners
    initEventListeners();

    // Start animation loop
    animate();

    // Update UI
    updateStepDescription('点击"提取特征"按钮开始卷积和池化过程');
}

// Get canvas aspect ratio
function getCanvasAspectRatio() {
    const canvas = document.getElementById('cnn-canvas');
    return canvas.clientWidth / canvas.clientHeight;
}

// Add lights to the scene
function addLights() {
    // Ambient light
    const ambientLight = new THREE.AmbientLight(0x404040, 0.6);
    scene.add(ambientLight);

    // Directional light
    const directionalLight = new THREE.DirectionalLight(0xffffff, 0.8);
    directionalLight.position.set(10, 20, 15);
    directionalLight.castShadow = true;
    directionalLight.shadow.mapSize.width = 2048;
    directionalLight.shadow.mapSize.height = 2048;
    scene.add(directionalLight);

    // Hemisphere light
    const hemisphereLight = new THREE.HemisphereLight(0x4361ee, 0xf72585, 0.3);
    scene.add(hemisphereLight);
}

// Add grid to the scene
function addGrid() {
    const gridHelper = new THREE.GridHelper(40, 40, COLORS.grid, COLORS.grid);
    gridHelper.position.y = -5;
    scene.add(gridHelper);

    // Add coordinate axes (X: red, Y: green, Z: blue)
    const axesHelper = new THREE.AxesHelper(15);
    scene.add(axesHelper);
}

// Initialize controls
function initControls() {
    // Create trackball controls as fallback
    controls = new THREE.TrackballControls(camera, renderer.domElement);
    controls.rotateSpeed = 0.8;
    controls.zoomSpeed = 1.2;
    controls.panSpeed = 0.35;
    controls.dynamicDampingFactor = 0.1;
    controls.minDistance = 10;
    controls.maxDistance = 100;

    // Set initial control mode
    controls.enabled = !flyControlsEnabled;

    // Add event listeners for flight controls
    setupFlightControls();
}

// Setup flight control event listeners
function setupFlightControls() {
    const canvas = document.getElementById('cnn-canvas');

    // Keyboard event listeners
    document.addEventListener('keydown', onKeyDown);
    document.addEventListener('keyup', onKeyUp);

    // Mouse event listeners
    canvas.addEventListener('mousedown', onMouseDown);
    canvas.addEventListener('mousemove', onMouseMove);
    canvas.addEventListener('mouseup', onMouseUp);
    canvas.addEventListener('click', onClick);

    // Prevent context menu on right click
    canvas.addEventListener('contextmenu', function(event) {
        event.preventDefault();
        return false;
    });

    // Lock pointer on click for first-person control
    canvas.requestPointerLock = canvas.requestPointerLock ||
                                canvas.mozRequestPointerLock ||
                                canvas.webkitRequestPointerLock;

    document.exitPointerLock = document.exitPointerLock ||
                               document.mozExitPointerLock ||
                               document.webkitExitPointerLock;

    // Pointer lock change event
    document.addEventListener('pointerlockchange', onPointerLockChange, false);
    document.addEventListener('mozpointerlockchange', onPointerLockChange, false);
    document.addEventListener('webkitpointerlockchange', onPointerLockChange, false);
}

// Pointer lock change handler
function onPointerLockChange() {
    const canvas = document.getElementById('cnn-canvas');
    if (document.pointerLockElement === canvas ||
        document.mozPointerLockElement === canvas ||
        document.webkitPointerLockElement === canvas) {
        mouseLocked = true;
        console.log('Pointer locked');
    } else {
        mouseLocked = false;
        console.log('Pointer unlocked');
        // Disable flight controls when pointer is unlocked
        if (flyControlsEnabled) {
            flyControlsEnabled = false;
            // Update controls target to match current camera direction
            if (controls) {
                const direction = new THREE.Vector3();
                camera.getWorldDirection(direction);
                const targetDistance = 10;
                controls.target.copy(camera.position.clone().add(direction.multiplyScalar(targetDistance)));
                controls.enabled = true;
                controls.update();
            }
            updateFlyStatus();
        }
    }
}

// Keyboard down handler
function onKeyDown(event) {
    switch(event.keyCode) {
        case 87: // W
            moveForward = true;
            break;
        case 83: // S
            moveBackward = true;
            break;
        case 65: // A
            moveLeft = true;
            break;
        case 68: // D
            moveRight = true;
            break;
        case 32: // Space
            moveUp = true;
            break;
        case 16: // Shift
            moveDown = true;
            break;
        case 70: // F - toggle flight controls
            toggleFlightMode();
            break;
        case 27: // ESC - exit pointer lock and disable flight controls
            if (mouseLocked && document.exitPointerLock) {
                document.exitPointerLock();
            }
            if (flyControlsEnabled) {
                flyControlsEnabled = false;
                console.log('Flight controls disabled (ESC)');
                // Update controls target to match current camera direction
                if (controls) {
                    const direction = new THREE.Vector3();
                    camera.getWorldDirection(direction);
                    const targetDistance = 10;
                    controls.target.copy(camera.position.clone().add(direction.multiplyScalar(targetDistance)));
                    controls.enabled = true;
                    controls.update();
                }
                updateFlyStatus();
            }
            break;
    }
}

// Keyboard up handler
function onKeyUp(event) {
    switch(event.keyCode) {
        case 87: // W
            moveForward = false;
            break;
        case 83: // S
            moveBackward = false;
            break;
        case 65: // A
            moveLeft = false;
            break;
        case 68: // D
            moveRight = false;
            break;
        case 32: // Space
            moveUp = false;
            break;
        case 16: // Shift
            moveDown = false;
            break;
    }
}

// Mouse down handler
function onMouseDown(event) {
    if (event.button === 0 && flyControlsEnabled) { // Left click only when flight mode is enabled
        const canvas = document.getElementById('cnn-canvas');
        if (canvas.requestPointerLock) {
            canvas.requestPointerLock();
        }
    }
}

// Mouse move handler
function onMouseMove(event) {
    if (mouseLocked && flyControlsEnabled) {
        const movementX = event.movementX || event.mozMovementX || event.webkitMovementX || 0;
        const movementY = event.movementY || event.mozMovementY || event.webkitMovementY || 0;

        mouseX += -movementX * mouseSensitivity;  // Invert X for natural mouse control
        mouseY += -movementY * mouseSensitivity;  // Invert Y for natural mouse control

        // Limit vertical look to prevent flipping
        mouseY = Math.max(-Math.PI/2, Math.min(Math.PI/2, mouseY));
    }
}

// Mouse up handler
function onMouseUp(event) {
    if (event.button === 0) { // Left click
        // mouseLocked = false; // Only unlock on ESC or right click
    }
}

// Click handler
function onClick(event) {
    // Focus canvas for keyboard events
    const canvas = document.getElementById('cnn-canvas');
    canvas.focus();
}

// Update flight controls (called in animate loop)
function updateFlyControls(deltaTime) {
    if (!flyControlsEnabled) return;

    // Calculate movement direction based on camera orientation
    velocity.x = 0;
    velocity.y = 0;
    velocity.z = 0;

    const forward = new THREE.Vector3(0, 0, -1);
    const right = new THREE.Vector3(1, 0, 0);

    // Apply camera rotation to movement vectors
    forward.applyQuaternion(camera.quaternion);
    right.applyQuaternion(camera.quaternion);

    // Normalize to horizontal plane
    forward.y = 0;
    forward.normalize();
    right.y = 0;
    right.normalize();

    // Calculate velocity
    if (moveForward) velocity.add(forward);
    if (moveBackward) velocity.sub(forward);
    if (moveLeft) velocity.sub(right);
    if (moveRight) velocity.add(right);
    if (moveUp) velocity.y += 1;
    if (moveDown) velocity.y -= 1;

    // Normalize diagonal movement
    if (velocity.length() > 0) {
        velocity.normalize();
    }

    // Apply speed and delta time
    velocity.multiplyScalar(moveSpeed * deltaTime);

    // Update camera position
    camera.position.add(velocity);

    // Update camera rotation based on mouse look
    camera.rotation.x = mouseY;    // Pitch (up/down)
    camera.rotation.y = mouseX;    // Yaw (left/right)

    // Reset camera roll
    camera.rotation.z = 0;
}

// Create input image (cat picture)
function createInputImage() {
    // Create a plane for the input image
    // 修改为正方形10×10以适应1024×1024图片的比例
    const geometry = new THREE.PlaneGeometry(10, 10);
    const textureLoader = new THREE.TextureLoader();

    // Try to load the cat image
    textureLoader.load('cat.png', function(texture) {
        // Use default texture orientation (Three.js handles flipY automatically)

        const material = new THREE.MeshPhongMaterial({
            map: texture,
            side: THREE.DoubleSide
        });
        const inputImage = new THREE.Mesh(geometry, material);
        inputImage.position.set(-25, 0, 0);
        // Rotate to face right (X positive direction)
        inputImage.rotation.y = -Math.PI / 2;
        scene.add(inputImage);
        animationObjects.inputImage = inputImage;

        // 注释掉红色边框和卷积核覆盖层，根据用户要求去掉红色玩意儿
        // const edges = new THREE.EdgesGeometry(geometry);
        // const border = new THREE.LineSegments(edges, new THREE.LineBasicMaterial({ color: COLORS.redBox }));
        // border.position.copy(inputImage.position);
        // border.rotation.copy(inputImage.rotation);
        // scene.add(border);
        //
        // // Add convolution kernel overlay (red box that moves over the image)
        // const kernelOverlayGeometry = new THREE.PlaneGeometry(2, 2); // Smaller than image
        // const kernelOverlayMaterial = new THREE.MeshBasicMaterial({
        //     color: COLORS.redBox,
        //     transparent: true,
        //     opacity: 0.4,
        //     side: THREE.DoubleSide
        // });
        // const kernelOverlay = new THREE.Mesh(kernelOverlayGeometry, kernelOverlayMaterial);
        // kernelOverlay.position.copy(inputImage.position);
        // kernelOverlay.position.x += 0.1; // Slight offset to avoid z-fighting
        // kernelOverlay.rotation.copy(inputImage.rotation);
        // scene.add(kernelOverlay);
        // animationObjects.kernelOverlay = kernelOverlay;

        // Add label
        addTextLabel('输入图像', inputImage.position.x, inputImage.position.y + 6, inputImage.position.z, 2);
    }, undefined, function(error) {
        console.error('Error loading cat.png:', error);
        // Fallback to colored plane
        const material = new THREE.MeshPhongMaterial({
            color: 0x808080,
            side: THREE.DoubleSide
        });
        const inputImage = new THREE.Mesh(geometry, material);
        inputImage.position.set(-25, 0, 0);
        // Rotate to face right (X positive direction)
        inputImage.rotation.y = -Math.PI / 2;
        scene.add(inputImage);
        animationObjects.inputImage = inputImage;

        // Add fallback texture pattern
        const canvas = document.createElement('canvas');
        canvas.width = 256;
        canvas.height = 256;
        const ctx = canvas.getContext('2d');
        ctx.fillStyle = '#606080';
        ctx.fillRect(0, 0, 256, 256);
        ctx.fillStyle = '#404060';
        ctx.fillRect(50, 50, 156, 156);
        ctx.fillStyle = '#8080a0';
        ctx.beginPath();
        ctx.arc(128, 128, 30, 0, Math.PI * 2);
        ctx.fill();

        const fallbackTexture = new THREE.CanvasTexture(canvas);
        material.map = fallbackTexture;
        material.needsUpdate = true;

        // Add red border
        const edges = new THREE.EdgesGeometry(geometry);
        const border = new THREE.LineSegments(edges, new THREE.LineBasicMaterial({ color: COLORS.redBox }));
        border.position.copy(inputImage.position);
        border.rotation.copy(inputImage.rotation);
        scene.add(border);

        // Add convolution kernel overlay (red box that moves over the image)
        const kernelOverlayGeometry = new THREE.PlaneGeometry(2, 2); // Smaller than image
        const kernelOverlayMaterial = new THREE.MeshBasicMaterial({
            color: COLORS.redBox,
            transparent: true,
            opacity: 0.4,
            side: THREE.DoubleSide
        });
        const kernelOverlay = new THREE.Mesh(kernelOverlayGeometry, kernelOverlayMaterial);
        kernelOverlay.position.copy(inputImage.position);
        kernelOverlay.position.x += 0.1; // Slight offset to avoid z-fighting
        kernelOverlay.rotation.copy(inputImage.rotation);
        scene.add(kernelOverlay);
        animationObjects.kernelOverlay = kernelOverlay;

        // Add label
        addTextLabel('输入图像', inputImage.position.x, inputImage.position.y + 6, inputImage.position.z, 2);
    });
}

// Create 28x28 grid overlay on input image
function createImageGridOverlay(inputImage) {
    if (!inputImage) return;

    const gridGroup = new THREE.Group();
    const gridMaterial = new THREE.LineBasicMaterial({ color: 0x00ff00, transparent: true, opacity: 0.5 });

    const width = 10; // Same as input image plane (正方形10×10)
    const height = 10;
    const cellWidth = width / GRID_SIZE;
    const cellHeight = height / GRID_SIZE;

    // Vertical lines
    for (let i = 0; i <= GRID_SIZE; i++) {
        const x = -width/2 + i * cellWidth;
        const points = [
            new THREE.Vector3(x, -height/2, 0),
            new THREE.Vector3(x, height/2, 0)
        ];
        const geometry = new THREE.BufferGeometry().setFromPoints(points);
        const line = new THREE.Line(geometry, gridMaterial);
        gridGroup.add(line);
    }

    // Horizontal lines
    for (let j = 0; j <= GRID_SIZE; j++) {
        const y = -height/2 + j * cellHeight;
        const points = [
            new THREE.Vector3(-width/2, y, 0),
            new THREE.Vector3(width/2, y, 0)
        ];
        const geometry = new THREE.BufferGeometry().setFromPoints(points);
        const line = new THREE.Line(geometry, gridMaterial);
        gridGroup.add(line);
    }

    // Position and rotate grid to match input image
    gridGroup.position.copy(inputImage.position);
    gridGroup.rotation.copy(inputImage.rotation);
    gridGroup.position.z += 0.01; // Slight offset to avoid z-fighting

    scene.add(gridGroup);
    animationObjects.inputGrid = gridGroup;
    inputGrid = gridGroup;
}

// Load image and compute 28x28 grid brightness
function loadImageAndComputeGrid() {
    return new Promise((resolve, reject) => {
        const img = new Image();
        img.crossOrigin = 'anonymous';
        img.src = 'cat.png';

        img.onload = function() {
            const canvas = document.createElement('canvas');
            const ctx = canvas.getContext('2d');
            canvas.width = img.width;
            canvas.height = img.height;
            ctx.drawImage(img, 0, 0);

            const imageData = ctx.getImageData(0, 0, img.width, img.height);
            const data = imageData.data;

            // Initialize grid data
            imageGridData = new Array(GRID_SIZE * GRID_SIZE);
            const cellWidth = img.width / GRID_SIZE;
            const cellHeight = img.height / GRID_SIZE;

            // Calculate average brightness for each grid cell
            for (let gridY = 0; gridY < GRID_SIZE; gridY++) {
                for (let gridX = 0; gridX < GRID_SIZE; gridX++) {
                    let totalBrightness = 0;
                    let pixelCount = 0;

                    const startX = Math.floor(gridX * cellWidth);
                    const startY = Math.floor(gridY * cellHeight);
                    const endX = Math.floor((gridX + 1) * cellWidth);
                    const endY = Math.floor((gridY + 1) * cellHeight);

                    for (let y = startY; y < endY; y++) {
                        for (let x = startX; x < endX; x++) {
                            const idx = (y * img.width + x) * 4;
                            const r = data[idx];
                            const g = data[idx + 1];
                            const b = data[idx + 2];
                            // Calculate brightness (luminance)
                            const brightness = 0.299 * r + 0.587 * g + 0.114 * b;
                            totalBrightness += brightness;
                            pixelCount++;
                        }
                    }

                    const avgBrightness = totalBrightness / pixelCount;
                    imageGridData[gridY * GRID_SIZE + gridX] = avgBrightness;
                }
            }

            console.log('Image grid data computed:', imageGridData.length, 'cells');
            resolve(imageGridData);
        };

        img.onerror = function(err) {
            console.error('Failed to load image for grid computation:', err);
            reject(err);
        };
    });
}

// Create output grid for displaying pseudo-color results
function createOutputGrid(positionX = 10, label = '') { // Remove default label
    const width = 8; // Same as input image
    const height = 10;
    const outputX = positionX; // Customizable position

    // Create group for output grid
    const gridGroup = new THREE.Group();

    // Create base plane (transparent background)
    const planeGeometry = new THREE.PlaneGeometry(width, height);
    const planeMaterial = new THREE.MeshBasicMaterial({
        color: 0x000000,
        transparent: true,
        opacity: 0.3,
        side: THREE.DoubleSide
    });
    const basePlane = new THREE.Mesh(planeGeometry, planeMaterial);
    basePlane.position.set(0, 0, 0);
    gridGroup.add(basePlane);

    // Create grid lines
    const gridMaterial = new THREE.LineBasicMaterial({
        color: 0xffffff,
        transparent: true,
        opacity: 0.3,
        side: THREE.DoubleSide
    });
    const cellWidth = width / GRID_SIZE;
    const cellHeight = height / GRID_SIZE;

    // Vertical lines
    for (let i = 0; i <= GRID_SIZE; i++) {
        const x = -width/2 + i * cellWidth;
        const points = [
            new THREE.Vector3(x, -height/2, 0),
            new THREE.Vector3(x, height/2, 0)
        ];
        const geometry = new THREE.BufferGeometry().setFromPoints(points);
        const line = new THREE.Line(geometry, gridMaterial);
        gridGroup.add(line);
    }

    // Horizontal lines
    for (let j = 0; j <= GRID_SIZE; j++) {
        const y = -height/2 + j * cellHeight;
        const points = [
            new THREE.Vector3(-width/2, y, 0),
            new THREE.Vector3(width/2, y, 0)
        ];
        const geometry = new THREE.BufferGeometry().setFromPoints(points);
        const line = new THREE.Line(geometry, gridMaterial);
        gridGroup.add(line);
    }

    // Position output grid (rotate to face left, opposite of input)
    gridGroup.position.set(outputX, 0, 0);
    gridGroup.rotation.y = Math.PI / 2; // Face left (negative X direction)

    scene.add(gridGroup);
    animationObjects.outputGrid = gridGroup;
    outputGrid = gridGroup;

    // Initialize output grid data
    outputGridData = new Array(GRID_SIZE * GRID_SIZE);
    for (let i = 0; i < outputGridData.length; i++) {
        outputGridData[i] = { r: 0, g: 0, b: 0, a: 0.5 }; // Default transparent gray
    }

    // Create cells for pseudo-color display
    createOutputGridCells(gridGroup);

    // Add label
    addTextLabel(label, outputX, 6, 0, 2);

    return gridGroup;
}

// Create a feature map grid at specified position
function createFeatureMapGrid(positionX = 10, label = '特征图', storeInState = null) {
    const width = 8;
    const height = 10;
    const outputX = positionX;

    // Create group for grid
    const gridGroup = new THREE.Group();

    // Create base plane (transparent background)
    const planeGeometry = new THREE.PlaneGeometry(width, height);
    const planeMaterial = new THREE.MeshBasicMaterial({
        color: 0x000000,
        transparent: true,
        opacity: 0.3,
        side: THREE.DoubleSide
    });
    const basePlane = new THREE.Mesh(planeGeometry, planeMaterial);
    basePlane.position.set(0, 0, 0);
    gridGroup.add(basePlane);

    // Create grid lines
    const gridMaterial = new THREE.LineBasicMaterial({
        color: 0xffffff,
        transparent: true,
        opacity: 0.3,
        side: THREE.DoubleSide
    });
    const cellWidth = width / GRID_SIZE;
    const cellHeight = height / GRID_SIZE;

    // Vertical lines
    for (let i = 0; i <= GRID_SIZE; i++) {
        const x = -width/2 + i * cellWidth;
        const points = [
            new THREE.Vector3(x, -height/2, 0),
            new THREE.Vector3(x, height/2, 0)
        ];
        const geometry = new THREE.BufferGeometry().setFromPoints(points);
        const line = new THREE.Line(geometry, gridMaterial);
        gridGroup.add(line);
    }

    // Horizontal lines
    for (let j = 0; j <= GRID_SIZE; j++) {
        const y = -height/2 + j * cellHeight;
        const points = [
            new THREE.Vector3(-width/2, y, 0),
            new THREE.Vector3(width/2, y, 0)
        ];
        const geometry = new THREE.BufferGeometry().setFromPoints(points);
        const line = new THREE.Line(geometry, gridMaterial);
        gridGroup.add(line);
    }

    // Position grid (rotate to face left, opposite of input)
    gridGroup.position.set(outputX, 0, 0.5); // Z offset to bring forward
    gridGroup.rotation.y = Math.PI / 2; // Face left (negative X direction)

    scene.add(gridGroup);

    // Create cells for pseudo-color display
    const cells = createFeatureMapCells(gridGroup);

    // Add label
    addTextLabel(label, outputX, 6, 0, 2);

    // Store in state if requested
    if (storeInState === 'horizontal') {
        edgeDetectionState.horizontalFeatureMap.grid = gridGroup;
        edgeDetectionState.horizontalFeatureMap.cells = cells;
    } else if (storeInState === 'vertical') {
        edgeDetectionState.verticalFeatureMap.grid = gridGroup;
        edgeDetectionState.verticalFeatureMap.cells = cells;
    }

    return { grid: gridGroup, cells: cells };
}

// Create individual cells for feature map grid
function createFeatureMapCells(gridGroup) {
    const width = 8;
    const height = 10;
    const cellWidth = width / GRID_SIZE;
    const cellHeight = height / GRID_SIZE;

    const cellGeometry = new THREE.PlaneGeometry(cellWidth * 0.9, cellHeight * 0.9);
    const cellMaterial = new THREE.MeshBasicMaterial({
        color: 0x808080,
        transparent: true,
        opacity: 0.5,
        side: THREE.DoubleSide,
        depthWrite: false
    });

    const cells = [];
    for (let gridY = 0; gridY < GRID_SIZE; gridY++) {
        for (let gridX = 0; gridX < GRID_SIZE; gridX++) {
            const cell = new THREE.Mesh(cellGeometry, cellMaterial.clone());
            const x = -width/2 + gridX * cellWidth + cellWidth/2;
            const y = height/2 - gridY * cellHeight - cellHeight/2;
            cell.position.set(x, y, 0.01);
            gridGroup.add(cell);
            cells.push(cell);
        }
    }
    return cells;
}

// Create individual cells for output grid (for coloring)
function createOutputGridCells(gridGroup) {
    const width = 8;
    const height = 10;
    const cellWidth = width / GRID_SIZE;
    const cellHeight = height / GRID_SIZE;

    const cellGeometry = new THREE.PlaneGeometry(cellWidth * 0.9, cellHeight * 0.9); // Slightly smaller than cell
    const cellMaterial = new THREE.MeshBasicMaterial({
        color: 0x808080,
        transparent: true,
        opacity: 0.5,
        side: THREE.DoubleSide,
        depthWrite: false
    });

    // Store cells in animationObjects for later color updates
    animationObjects.outputCells = [];

    for (let gridY = 0; gridY < GRID_SIZE; gridY++) {
        for (let gridX = 0; gridX < GRID_SIZE; gridX++) {
            const cell = new THREE.Mesh(cellGeometry, cellMaterial.clone());
            const x = -width/2 + gridX * cellWidth + cellWidth/2;
            const y = -height/2 + gridY * cellHeight + cellHeight/2;
            cell.position.set(x, y, 0.01); // Slightly above grid lines

            gridGroup.add(cell);
            animationObjects.outputCells.push(cell);
        }
    }
}

// Create 3x3 sliding window
function createSlidingWindow() {
    const windowSize = 3;
    const cellSize = 10 / GRID_SIZE; // Cell width in world units (使用新宽度10)

    const windowGroup = new THREE.Group();

    // Create 3x3 grid cells
    for (let y = 0; y < windowSize; y++) {
        for (let x = 0; x < windowSize; x++) {
            const cellGeometry = new THREE.PlaneGeometry(cellSize * 0.9, cellSize * 0.9);
            const cellMaterial = new THREE.MeshBasicMaterial({
                color: 0xffffff,
                transparent: true,
                opacity: 0,
                side: THREE.DoubleSide
            });

            const cell = new THREE.Mesh(cellGeometry, cellMaterial);
            const posX = (x - 1) * cellSize; // Center the window
            const posY = (1 - y) * cellSize; // Invert Y for correct orientation

            cell.position.set(posX, posY, 0);
            cell.userData = { x, y }; // Store grid coordinates

            windowGroup.add(cell);
        }
    }

    // Add border
    const borderGeometry = new THREE.PlaneGeometry(cellSize * 3, cellSize * 3);
    const borderMaterial = new THREE.LineBasicMaterial({
        color: 0xffff00,
        linewidth: 2
    });
    const border = new THREE.LineSegments(
        new THREE.EdgesGeometry(borderGeometry),
        borderMaterial
    );
    windowGroup.add(border);

    // Position window initially at top-left of input image
    windowGroup.position.set(-25, 0, 0); // Same as input image position
    windowGroup.rotation.y = -Math.PI / 2; // Match input image rotation
    windowGroup.position.z += 0.02; // Above grid and image

    scene.add(windowGroup);
    animationObjects.slidingWindow = windowGroup;
    slidingWindow = windowGroup;

    // Set initial window style (horizontal scan: column 3 white)
    setWindowStyle('horizontal');
}

// Set sliding window style (horizontal or vertical)
function setWindowStyle(scanType) {
    const windowGroup = animationObjects.slidingWindow;
    if (!windowGroup) return;

    edgeScanState.scanType = scanType;

    // Reset all cells to transparent
    windowGroup.children.forEach(child => {
        if (child.isMesh && child.userData) {
            child.material.opacity = 0;
            child.material.color.set(0xffffff);
        }
    });

    // Set white cells based on scan type
    windowGroup.children.forEach(child => {
        if (child.isMesh && child.userData) {
            const { x, y } = child.userData;

            if (scanType === 'horizontal') {
                // Horizontal scan: highlight column 3 (x=2, 0-indexed)
                if (x === 2) {
                    child.material.opacity = 0.8;
                    child.material.color.set(0xffffff);
                }
            } else if (scanType === 'vertical') {
                // Vertical scan: highlight row 1 (y=0, 0-indexed)
                if (y === 0) {
                    child.material.opacity = 0.8;
                    child.material.color.set(0xffffff);
                }
            }
        }
    });
}

// Update output grid cell color
function updateOutputCell(gridX, gridY, response) {
    const cellIndex = gridY * GRID_SIZE + gridX;
    const cell = animationObjects.outputCells[cellIndex];
    if (!cell) return;

    let color, opacity;

    if (response > 0) {
        // Positive response: red (dark to bright)
        color = new THREE.Color(0xff0000);
        opacity = Math.min(Math.abs(response) / 100, 0.8);
    } else if (response < 0) {
        // Negative response: blue (bright to dark)
        color = new THREE.Color(0x0000ff);
        opacity = Math.min(Math.abs(response) / 100, 0.8);
    } else {
        // No change: transparent gray
        color = new THREE.Color(0x808080);
        opacity = 0.3;
    }

    cell.material.color.copy(color);
    cell.material.opacity = opacity;
    cell.material.side = THREE.DoubleSide; // Ensure double-sided
    cell.material.transparent = true; // Ensure transparency
    cell.material.depthWrite = false; // Fix transparency sorting
    cell.material.needsUpdate = true;

    // Store in output grid data
    outputGridData[cellIndex] = {
        r: color.r * 255,
        g: color.g * 255,
        b: color.b * 255,
        a: opacity * 255
    };
}

// Update a specific cell in a feature map grid
function updateFeatureMapCell(gridX, gridY, response, cells) {
    const cellIndex = gridY * GRID_SIZE + gridX;
    const cell = cells[cellIndex];
    if (!cell) return;

    let color, opacity;

    if (response > 0) {
        // Positive response: red (dark to bright)
        color = new THREE.Color(0xff0000);
        opacity = Math.min(Math.abs(response) / 100, 0.8);
    } else if (response < 0) {
        // Negative response: blue (bright to dark)
        color = new THREE.Color(0x0000ff);
        opacity = Math.min(Math.abs(response) / 100, 0.8);
    } else {
        // No change: transparent gray
        color = new THREE.Color(0x808080);
        opacity = 0.3;
    }

    cell.material.color.copy(color);
    cell.material.opacity = opacity;
    cell.material.side = THREE.DoubleSide; // Ensure double-sided
    cell.material.transparent = true; // Ensure transparency
    cell.material.depthWrite = false; // Fix transparency sorting
    cell.material.needsUpdate = true;
}

// Compute edge response for current window position
function computeEdgeResponse(gridX, gridY, scanType) {
    if (!imageGridData) return 0;

    let response = 0;

    if (scanType === 'horizontal') {
        // Horizontal edge detection (left-right)
        // Compare left column (x=0) with right column (x=2)
        let leftSum = 0;
        let rightSum = 0;
        let count = 0;

        for (let wy = 0; wy < 3; wy++) {
            const imageY = gridY + wy;
            if (imageY >= GRID_SIZE) continue;

            // Left column (x=0)
            const leftIndex = imageY * GRID_SIZE + (gridX + 0);
            if (leftIndex < imageGridData.length) {
                leftSum += imageGridData[leftIndex];
                count++;
            }

            // Right column (x=2)
            const rightIndex = imageY * GRID_SIZE + (gridX + 2);
            if (rightIndex < imageGridData.length) {
                rightSum += imageGridData[rightIndex];
                count++;
            }
        }

        if (count > 0) {
            response = rightSum - leftSum; // Positive if right is brighter
        }
    } else if (scanType === 'vertical') {
        // Vertical edge detection (top-bottom)
        // Compare top row (y=0) with bottom row (y=2)
        let topSum = 0;
        let bottomSum = 0;
        let count = 0;

        for (let wx = 0; wx < 3; wx++) {
            const imageX = gridX + wx;
            if (imageX >= GRID_SIZE) continue;

            // Top row (y=0)
            const topIndex = (gridY + 0) * GRID_SIZE + imageX;
            if (topIndex < imageGridData.length) {
                topSum += imageGridData[topIndex];
                count++;
            }

            // Bottom row (y=2)
            const bottomIndex = (gridY + 2) * GRID_SIZE + imageX;
            if (bottomIndex < imageGridData.length) {
                bottomSum += imageGridData[bottomIndex];
                count++;
            }
        }

        if (count > 0) {
            response = bottomSum - topSum; // Positive if bottom is brighter
        }
    }

    return response;
}

// Initialize edge detection system
function initEdgeDetection() {
    // Load image and compute grid
    loadImageAndComputeGrid().then(() => {
        console.log('Image grid data loaded successfully');

        // Create input image grid overlay
        if (animationObjects.inputImage) {
            createImageGridOverlay(animationObjects.inputImage);
        }

        // Create sliding window
        createSlidingWindow();

        // Create output grid but hide it initially
        createOutputGrid();
        if (animationObjects.outputGrid) {
            animationObjects.outputGrid.visible = false;
        }
    }).catch(err => {
        console.error('Failed to initialize edge detection:', err);
    });
}


// Move sliding window to grid position
function moveSlidingWindow(gridX, gridY) {
    const windowGroup = animationObjects.slidingWindow;
    if (!windowGroup) return;

    const inputImage = animationObjects.inputImage;
    if (!inputImage) return;

    // Calculate position in world coordinates
    // Input image: width=10 (Z axis after rotation), height=10 (Y axis)
    // Image center at (-25, 0, 0), rotated -90° around Y
    // So left edge at z = -5, right edge at z = 5
    // Top edge at y = 5, bottom edge at y = -5
    const cellSize = 10 / GRID_SIZE; // World units per grid cell (使用新宽度10)

    // Window center position relative to image top-left corner
    // gridX, gridY are the top-left corner of the 3x3 window
    const zPos = -5 + gridX * cellSize + cellSize * 1.5; // Center of 3x3 window in Z
    const yPos = 5 - gridY * cellSize - cellSize * 1.5;  // Center of 3x3 window in Y (Y up)

    windowGroup.position.x = inputImage.position.x + 0.02; // Slightly in front of image
    windowGroup.position.y = inputImage.position.y + yPos;
    windowGroup.position.z = inputImage.position.z + zPos;
}

// Reset output grid
function resetOutputGrid() {
    if (!animationObjects.outputCells) return;

    animationObjects.outputCells.forEach(cell => {
        cell.material.color.set(0x808080);
        cell.material.opacity = 0.3;
        cell.material.needsUpdate = true;
    });

    // Reset output grid data
    if (outputGridData) {
        for (let i = 0; i < outputGridData.length; i++) {
            outputGridData[i] = { r: 128, g: 128, b: 128, a: 128 };
        }
    }

    edgeScanState.isScanning = false;
    edgeScanState.scanCompleted = false;
}

// Create convolution layers
function createConvolutionLayers() {
    const convLayers = [];

    // First convolution layer
    const conv1 = createConvLayer(-15, 0, 0, 1);
    convLayers.push(conv1);

    // Second convolution layer (smaller, further right)
    const conv2 = createConvLayer(-5, -2, 5, 2);
    convLayers.push(conv2);

    animationObjects.convLayers = convLayers;
}

// Create a convolution layer
function createConvLayer(x, y, z, layerNum) {
    const layer = {
        kernel: null,
        featureMaps: [],
        redBoxes: [],
        dashedLines: []
    };

    // Create convolution kernel (cube)
    const kernelGeometry = new THREE.BoxGeometry(2, 2, 2);
    const kernelMaterial = new THREE.MeshPhongMaterial({
        color: COLORS.convKernel,
        transparent: true,
        opacity: 0.8
    });
    const kernel = new THREE.Mesh(kernelGeometry, kernelMaterial);
    kernel.position.set(x, y, z);
    kernel.castShadow = true;
    scene.add(kernel);
    layer.kernel = kernel;

    // Create feature maps (planes)
    const featureMapSpacing = 3;
    for (let i = 0; i < 4; i++) {
        const fmX = x + 5 + (i % 2) * featureMapSpacing;
        const fmZ = z + (Math.floor(i / 2) - 0.5) * featureMapSpacing;

        const fmGeometry = new THREE.PlaneGeometry(4, 4);
        const fmMaterial = new THREE.MeshPhongMaterial({
            color: COLORS.featureMap,
            transparent: true,
            opacity: 0.6,
            side: THREE.DoubleSide
        });
        const featureMap = new THREE.Mesh(fmGeometry, fmMaterial);
        featureMap.position.set(fmX, y, fmZ);
        // Rotate to face right (X positive direction)
        featureMap.rotation.y = -Math.PI / 2;
        scene.add(featureMap);
        layer.featureMaps.push(featureMap);
        featureMaps.push(featureMap);

        // Add red boxes (2x2) on feature map
        const redBoxGeometry = new THREE.BoxGeometry(1, 1, 0.1);
        const redBoxMaterial = new THREE.MeshBasicMaterial({
            color: COLORS.redBox,
            transparent: true,
            opacity: 0.5
        });
        const redBox = new THREE.Mesh(redBoxGeometry, redBoxMaterial);
        redBox.position.set(fmX - 0.5, y + 0.01, fmZ - 0.5);
        // Rotate to match feature map orientation
        redBox.rotation.y = -Math.PI / 2;
        scene.add(redBox);
        layer.redBoxes.push(redBox);

        // Create dashed line from kernel to feature map
        const dashedLine = createDashedLine(
            kernel.position.x + 1, kernel.position.y, kernel.position.z,
            featureMap.position.x - 2, featureMap.position.y, featureMap.position.z,
            COLORS.dashedLine
        );
        scene.add(dashedLine);
        layer.dashedLines.push(dashedLine);
    }

    // Add label
    addTextLabel(`卷积层 ${layerNum}`, x, y + 3, z, 1.5);

    return layer;
}

// Create pooling layers
function createPoolingLayers() {
    const poolLayers = [];

    // First pooling layer
    const pool1 = createPoolLayer(-10, -1, 0, 1);
    poolLayers.push(pool1);

    // Second pooling layer
    const pool2 = createPoolLayer(0, -3, 5, 2);
    poolLayers.push(pool2);

    animationObjects.poolLayers = poolLayers;
}

// Create a pooling layer
function createPoolLayer(x, y, z, layerNum) {
    const layer = {
        poolingMaps: [],
        blueBoxes: [],
        dashedLines: []
    };

    // Create pooling maps (planes)
    const poolMapSpacing = 2.5;
    for (let i = 0; i < 4; i++) {
        const pmX = x + (i % 2) * poolMapSpacing;
        const pmZ = z + (Math.floor(i / 2) - 0.5) * poolMapSpacing;

        const pmGeometry = new THREE.PlaneGeometry(2, 2);
        const pmMaterial = new THREE.MeshPhongMaterial({
            color: COLORS.poolingMap,
            transparent: true,
            opacity: 0.6,
            side: THREE.DoubleSide
        });
        const poolingMap = new THREE.Mesh(pmGeometry, pmMaterial);
        poolingMap.position.set(pmX, y, pmZ);
        // Rotate to face right (X positive direction)
        poolingMap.rotation.y = -Math.PI / 2;
        scene.add(poolingMap);
        layer.poolingMaps.push(poolingMap);
        poolingMaps.push(poolingMap);

        // Add blue boxes (1x1) on pooling map
        const blueBoxGeometry = new THREE.BoxGeometry(0.8, 0.8, 0.1);
        const blueBoxMaterial = new THREE.MeshBasicMaterial({
            color: COLORS.blueBox,
            transparent: true,
            opacity: 0.5
        });
        const blueBox = new THREE.Mesh(blueBoxGeometry, blueBoxMaterial);
        blueBox.position.set(pmX, y + 0.01, pmZ);
        // Rotate to match pooling map orientation
        blueBox.rotation.y = -Math.PI / 2;
        scene.add(blueBox);
        layer.blueBoxes.push(blueBox);

        // Create dashed line from corresponding feature map to pooling map
        // (This will be connected during animation)
    }

    // Add label
    addTextLabel(`池化层 ${layerNum}`, x, y + 2, z, 1.5);

    return layer;
}

// Create neural network
function createNeuralNetwork() {
    const network = {
        inputNeurons: [],
        hiddenNeurons1: [], // First hidden layer (5 neurons)
        hiddenNeurons2: [], // Second hidden layer (5 neurons)
        outputNeurons: [],
        connections: []
    };

    // Create input neurons (12 neurons for 12 feature maps)
    const inputLabels = ['横条纹', '竖条纹', '斜条纹', '米字图案', '圆点', '圆环',
                         '褐色', '蓝色', '白色', '黄色', '黑色', '绿色'];
    // Create distinct colors for each feature
    const inputColors = [
        0xff0000, // 横条纹 - Red
        0x00ff00, // 竖条纹 - Green
        0x0000ff, // 斜条纹 - Blue
        0xff00ff, // 米字图案 - Magenta
        0xffff00, // 圆点 - Yellow
        0x00ffff, // 圆环 - Cyan
        0x8b4513, // 褐色 - Brown
        0x4169e1, // 蓝色 - Royal Blue
        0xffffff, // 白色 - White
        0xffd700, // 黄色 - Gold
        0x000000, // 黑色 - Black
        0x32cd32  // 绿色 - Lime Green
    ];

    // Position 12 neurons evenly spaced in Z direction
    const totalSpan = 45; // Total Z span for 12 neurons (increased for more spacing)
    const startZ = -totalSpan/2 + 1.5; // Start position, slightly offset
    const spacing = totalSpan / 12;

    for (let i = 0; i < 12; i++) {
        const zPos = startZ + i * spacing;
        const neuron = createNeuron(20, 0, zPos, 0.5, inputColors[i]);
        // Store label for activation display
        neuron.label = inputLabels[i];
        neuron.imageUrl = null; // Input layer has no images
        network.inputNeurons.push(neuron);
        neurons.push(neuron);
        // Add text label below neuron
        addTextLabel(inputLabels[i], 20, -2, zPos, 2, inputColors[i]);
    }

    // Create first hidden layer (5 neurons: 褐色圆, 蓝圆环 + 3 features)
    const hidden1Span = 40;
    const hidden1StartZ = -hidden1Span/2;
    const hidden1Spacing = hidden1Span / 4; // For 5 neurons, 4 intervals
    const hidden1Labels = ['褐色圆', '蓝圆环', '特征3', '特征4', '特征5'];
    const hidden1Colors = [
        0x8b4513, // 褐色圆 - Brown
        0x4169e1, // 蓝圆环 - Royal Blue
        0xff00ff, // 特征3 - Magenta
        0xffff00, // 特征4 - Yellow
        0x00ffff  // 特征5 - Cyan
    ];
    for (let i = 0; i < 5; i++) {
        const zPos = hidden1StartZ + i * hidden1Spacing;
        const neuron = createNeuron(30, 0, zPos, 0.65, hidden1Colors[i]);
        // Store label for activation display
        neuron.label = hidden1Labels[i];
        neuron.imageUrl = null; // First hidden layer has no images
        network.hiddenNeurons1.push(neuron);
        neurons.push(neuron);
        // Add label below neuron
        addTextLabel(hidden1Labels[i], 30, -2, zPos, 2, hidden1Colors[i]);
    }

    // Create second hidden layer (5 neurons: 特征1-特征5 with images)
    const hidden2Span = 40;
    const hidden2StartZ = -hidden2Span/2;
    const hidden2Spacing = hidden2Span / 4; // For 5 neurons, 4 intervals
    const hidden2Labels = ['特征1', '特征2', '特征3', '特征4', '特征5'];
    const hidden2ActivationLabels = ['眼睛', '耳朵', '嘴巴', '胡须', '特征5']; // Labels shown during activation
    const imageUrls = [
        'cat_eye.png',
        'cat_ear.png',
        'cat_mouth.png',
        'cat_whiskers.png',
        null // No image for last neuron
    ];
    for (let i = 0; i < 5; i++) {
        const zPos = hidden2StartZ + i * hidden2Spacing;
        // Create normal neuron
        const neuron = createNeuron(40, 0, zPos, 0.7, 0xffffff); // White color
        // Store activation label and image URL for activation display
        neuron.activationLabel = hidden2ActivationLabels[i]; // Label shown during activation
        neuron.displayLabel = hidden2Labels[i]; // Label shown permanently below neuron
        neuron.imageUrl = imageUrls[i];
        network.hiddenNeurons2.push(neuron);
        neurons.push(neuron);

        // Add permanent label below neuron
        addTextLabel(hidden2Labels[i], 40, -2, zPos, 2, 0xffffff);

        // Add image sprite to the right of the neuron if image exists (initially hidden)
        if (imageUrls[i]) {
            const imageSprite = addImageSprite(imageUrls[i], 43, 0, zPos, 3, 3, 0); // Start with opacity 0
            // Store reference to sprite so it can be faded in during activation
            neuron.imageSprite = imageSprite;
        }
    }

    // Create output neurons (4 neurons)
    const outputLabels = ['猫', '狗', '海豚', '大象'];
    for (let i = 0; i < 4; i++) {
        const neuron = createNeuron(55, 0, -6 + i * 5, 0.8, 0xf72585);
        // Store label for activation display
        neuron.label = outputLabels[i];
        neuron.imageUrl = null; // Output layer has no images
        network.outputNeurons.push(neuron);
        neurons.push(neuron);
        // Add label below neuron
        addTextLabel(outputLabels[i], 55, -2, -6 + i * 5, 2, 0xf72585);
    }

    // Create connections between neurons with weights
    // Input to hidden1 connections (specific connections + random)
    for (let i = 0; i < network.inputNeurons.length; i++) {
        for (let j = 0; j < network.hiddenNeurons1.length; j++) {
            // Check if this connection should be created based on specific patterns
            let shouldConnect = false;

            // 褐色(索引6) + 圆点(索引4) 褐色圆(索引0)
            if ((i === 6 || i === 4) && j === 0) {
                shouldConnect = true;
            }
            // 蓝色(索引7) + 圆环(索引5) 蓝圆环(索引1)
            else if ((i === 7 || i === 5) && j === 1) {
                shouldConnect = true;
            }
            // Other connections: random chance (40% probability for demonstration)
            else if (Math.random() < 0.4) {
                shouldConnect = true;
            }

            if (shouldConnect) {
                const weight = (Math.random() * 20 - 10).toFixed(1);
                const connection = createNeuronConnection(
                    network.inputNeurons[i],
                    network.hiddenNeurons1[j],
                    weight
                );
                network.connections.push(connection);
                connections.push(connection);
            }
        }
    }

    // Hidden1 to hidden2 connections (specific connections + random)
    for (let i = 0; i < network.hiddenNeurons1.length; i++) {
        for (let j = 0; j < network.hiddenNeurons2.length; j++) {
            // Check if this connection should be created based on specific patterns
            let shouldConnect = false;

            // 褐色圆(索引0) + 蓝圆环(索引1) 猫眼珠(索引0)
            if ((i === 0 || i === 1) && j === 0) {
                shouldConnect = true;
            }
            // Other connections: random chance (40% probability for demonstration)
            else if (Math.random() < 0.4) {
                shouldConnect = true;
            }

            if (shouldConnect) {
                const weight = (Math.random() * 20 - 10).toFixed(1);
                const connection = createNeuronConnection(
                    network.hiddenNeurons1[i],
                    network.hiddenNeurons2[j],
                    weight
                );
                network.connections.push(connection);
                connections.push(connection);
            }
        }
    }

    // Hidden2 to output connections (full connection)
    for (let i = 0; i < network.hiddenNeurons2.length; i++) {
        for (let j = 0; j < network.outputNeurons.length; j++) {
            const weight = (Math.random() * 20 - 10).toFixed(1);
            const connection = createNeuronConnection(
                network.hiddenNeurons2[i],
                network.outputNeurons[j],
                weight
            );
            network.connections.push(connection);
            connections.push(connection);
        }
    }

    animationObjects.neuralNetwork = network;
}

// Create a neuron (sphere)
function createNeuron(x, y, z, radius, color) {
    const geometry = new THREE.SphereGeometry(radius, 16, 16);
    const material = new THREE.MeshPhongMaterial({
        color: color,
        shininess: 100,
        transparent: true,
        opacity: 0.9
    });
    const neuron = new THREE.Mesh(geometry, material);
    neuron.position.set(x, y, z);
    neuron.castShadow = true;
    scene.add(neuron);
    return neuron;
}

// Add image sprite near a position
function addImageSprite(imageUrl, x, y, z, width = 2, height = 2, initialOpacity = 0) {
    const textureLoader = new THREE.TextureLoader();
    const texture = textureLoader.load(imageUrl);
    const material = new THREE.SpriteMaterial({
        map: texture,
        depthTest: false,  // Ensure sprite is always visible
        transparent: true,
        opacity: initialOpacity
    });
    const sprite = new THREE.Sprite(material);
    sprite.position.set(x, y, z);
    sprite.scale.set(width, height, 1);
    scene.add(sprite);
    return sprite;
}

// Fade in image sprite
function fadeInImageSprite(sprite, duration = 500) {
    if (!sprite || !sprite.material) return;

    sprite.material.transparent = true;
    sprite.material.opacity = 0;

    new TWEEN.Tween(sprite.material)
        .to({ opacity: 1 }, duration)
        .start();
}

// Show activation hint for a neuron (text + image)
function showNeuronActivation(neuron) {
    const activationHints = [];
    const pos = neuron.position;

    // Determine which label to show during activation
    const labelToShow = neuron.activationLabel || neuron.label;

    // Show text label above neuron
    if (labelToShow) {
        const color = neuron.activationLabel ? 0xffffff : 0xffff00;
        const textLabel = addTextLabel(labelToShow, pos.x, pos.y + 3, pos.z, 1.5, color);
        activationHints.push(textLabel);
    }

    // Fade in image sprite if it exists and is not already visible
    if (neuron.imageSprite && neuron.imageSprite.material.opacity < 1) {
        fadeInImageSprite(neuron.imageSprite);
        // Note: image sprite is NOT added to activationHints so it won't be removed
    }

    return activationHints;
}

// Remove activation hints
function removeActivationHints(hints) {
    if (hints && hints.length > 0) {
        hints.forEach(hint => {
            if (hint.parent) {
                scene.remove(hint);
            }
        });
    }
}

// Create connection between neurons with weight label
let connectionCounter = 0;
function createNeuronConnection(neuron1, neuron2, weight) {
    const points = [
        new THREE.Vector3(neuron1.position.x, neuron1.position.y, neuron1.position.z),
        new THREE.Vector3(neuron2.position.x, neuron2.position.y, neuron2.position.z)
    ];

    const geometry = new THREE.BufferGeometry().setFromPoints(points);
    const material = new THREE.LineDashedMaterial({
        color: COLORS.dashedLine,
        dashSize: 0.5,
        gapSize: 0.2,
        linewidth: 1
    });

    const line = new THREE.Line(geometry, material);
    line.computeLineDistances();
    scene.add(line);

    // Add weight label at midpoint with offset to avoid overlap
    const midX = (neuron1.position.x + neuron2.position.x) / 2;
    // Alternate Y position to stagger labels
    const offsetY = (connectionCounter % 3) * 0.8 - 0.8; 
    const midY = (neuron1.position.y + neuron2.position.y) / 2 + 1.0 + offsetY;
    const midZ = (neuron1.position.z + neuron2.position.z) / 2;
    
    connectionCounter++;

    const weightLabel = addTextLabel(weight, midX, midY, midZ, 2, 0xffffff);

    return {
        line: line,
        neuron1: neuron1,
        neuron2: neuron2,
        weight: weight,
        label: weightLabel
    };
}

// Create data flow arrows
function createDataFlowArrows() {
    // Will be created during animation
}

// Create dashed line
function createDashedLine(x1, y1, z1, x2, y2, z2, color) {
    const points = [
        new THREE.Vector3(x1, y1, z1),
        new THREE.Vector3(x2, y2, z2)
    ];

    const geometry = new THREE.BufferGeometry().setFromPoints(points);
    const material = new THREE.LineDashedMaterial({
        color: color,
        dashSize: 0.3,
        gapSize: 0.2,
        linewidth: 1
    });

    const line = new THREE.Line(geometry, material);
    line.computeLineDistances();
    return line;
}

// Add text label to scene
function addTextLabel(text, x, y, z, size, color = COLORS.text) {
    const canvas = document.createElement('canvas');
    const context = canvas.getContext('2d');
    canvas.width = 256;
    canvas.height = 128;

    context.fillStyle = 'rgba(0, 0, 0, 0)';
    context.fillRect(0, 0, canvas.width, canvas.height);

    context.font = 'bold ' + (size * 20) + 'px Arial';
    context.fillStyle = '#' + color.toString(16).padStart(6, '0');
    context.textAlign = 'center';
    context.textBaseline = 'middle';
    context.fillText(text, canvas.width / 2, canvas.height / 2);

    const texture = new THREE.CanvasTexture(canvas);
    const material = new THREE.SpriteMaterial({ map: texture });
    const sprite = new THREE.Sprite(material);
    sprite.position.set(x, y, z);
    sprite.scale.set(size * 2, size, size);
    scene.add(sprite);

    return sprite;
}

// Update existing text label
function updateTextLabel(sprite, text, color = COLORS.text) {
    const canvas = document.createElement('canvas');
    const context = canvas.getContext('2d');
    canvas.width = 256;
    canvas.height = 128;

    context.fillStyle = 'rgba(0, 0, 0, 0)';
    context.fillRect(0, 0, canvas.width, canvas.height);

    // Use existing scale to determine size
    const size = sprite.scale.y; // scale.y is size
    context.font = 'bold ' + (size * 20) + 'px Arial';
    context.fillStyle = '#' + color.toString(16).padStart(6, '0');
    context.textAlign = 'center';
    context.textBaseline = 'middle';
    context.fillText(text, canvas.width / 2, canvas.height / 2);

    const texture = new THREE.CanvasTexture(canvas);
    sprite.material.map = texture;
    sprite.material.needsUpdate = true;
}

// Initialize event listeners
function initEventListeners() {
    // Button event listeners - use detailed versions
    document.getElementById('extract-features').addEventListener('click', detailedExtractFeatures);
    document.getElementById('process-features').addEventListener('click', startProcessFeatures);
    document.getElementById('adjust-params').addEventListener('click', startAdjustParams);
    document.getElementById('reset').addEventListener('click', resetVisualization);

    // Animation speed slider
    const speedSlider = document.getElementById('speed-slider');
    const speedValue = document.getElementById('speed-value');
    const speedInput = document.getElementById('speed-input');

    speedSlider.addEventListener('input', function() {
        animationSpeed = parseInt(this.value);
        speedValue.textContent = animationSpeed;
        speedInput.value = animationSpeed;
    });

    speedInput.addEventListener('input', function() {
        let value = parseInt(this.value);
        if (isNaN(value)) return;
        // Clamp value between min and max
        if (value < 1) value = 1;
        if (value > 5) value = 5;
        animationSpeed = value;
        speedValue.textContent = animationSpeed;
        speedSlider.value = animationSpeed;
    });

    // Window resize
    window.addEventListener('resize', onWindowResize);
}

// Toggle flight mode
function toggleFlightMode() {
    flyControlsEnabled = !flyControlsEnabled;

    if (flyControlsEnabled) {
        console.log('Flight controls enabled');
        // Sync mouse look angles with current camera rotation
        mouseX = camera.rotation.y;
        mouseY = Math.max(-Math.PI/2, Math.min(Math.PI/2, camera.rotation.x));
        if (controls) controls.enabled = false;
        // Request pointer lock if not already locked
        const canvas = document.getElementById('cnn-canvas');
        if (!mouseLocked && canvas.requestPointerLock) {
            canvas.requestPointerLock();
        }
    } else {
        console.log('Flight controls disabled');
        // Update controls target to match current camera direction
        if (controls) {
            const direction = new THREE.Vector3();
            camera.getWorldDirection(direction);
            const targetDistance = 10;
            controls.target.copy(camera.position.clone().add(direction.multiplyScalar(targetDistance)));
            controls.enabled = true;
            controls.update();
        }
        // Exit pointer lock
        if (mouseLocked && document.exitPointerLock) {
            document.exitPointerLock();
        }
    }
}



// Window resize handler
function onWindowResize() {
    const canvas = document.getElementById('cnn-canvas');
    camera.aspect = getCanvasAspectRatio();
    camera.updateProjectionMatrix();
    renderer.setSize(canvas.clientWidth, canvas.clientHeight);
}

// Animation loop
function animate() {
    animationId = requestAnimationFrame(animate);

    // Calculate delta time
    const currentTime = Date.now();
    const deltaTime = lastTime ? (currentTime - lastTime) / 1000 : 0.016; // Default to 60fps
    lastTime = currentTime;

    // Update controls based on mode
    if (flyControlsEnabled) {
        updateFlyControls(deltaTime);
    } else if (controls) {
        controls.update();
    }

    // Update Tween.js
    if (typeof TWEEN !== 'undefined') {
        TWEEN.update();
    }

    // Render scene
    renderer.render(scene, camera);
}

// Start extraction features animation - detailed version
function detailedExtractFeatures() {
    if (currentStep !== 0 || edgeDetectionState.isActive || secondConvState.isActive) return;

    currentStep = 1;
    updateStepDescription('');
    disableButtonsExcept('extract-features');

    // Stop any ongoing edge scanning
    edgeScanState.isScanning = false;
    edgeScanState.scanCompleted = false;

    // Reset edge detection state (preserve position data)
    edgeDetectionState.isActive = false;
    edgeDetectionState.currentStep = 0;
    // Reset feature map data but keep position info
    if (edgeDetectionState.horizontalFeatureMap) {
        edgeDetectionState.horizontalFeatureMap.data = null;
        edgeDetectionState.horizontalFeatureMap.grid = null;
        edgeDetectionState.horizontalFeatureMap.cells = null;
    }
    if (edgeDetectionState.verticalFeatureMap) {
        edgeDetectionState.verticalFeatureMap.data = null;
        edgeDetectionState.verticalFeatureMap.grid = null;
        edgeDetectionState.verticalFeatureMap.cells = null;
    }
    edgeDetectionState.poolingMaps = [];
    edgeDetectionState.featureMapsGenerated = false;
    edgeDetectionState.poolingCompleted = false;

    // Reset second convolution state
    secondConvState.isActive = false;
    secondConvState.currentStep = 0;
    secondConvState.inputPoolingMaps = [];
    secondConvState.convMaps = [];
    secondConvState.poolingMaps = [];
    secondConvState.convMapData = [];
    secondConvState.secondPoolingMapData = [];
    secondConvState.currentInputMap = 0;
    secondConvState.currentKernel = 0;
    secondConvState.convScanX = 0;
    secondConvState.convScanY = 0;
    secondConvState.poolScanX = 0;
    secondConvState.poolScanY = 0;
    secondConvState.secondPoolingCompleted = false;

    // Remove existing pooling maps if any
    if (animationObjects.poolingMaps) {
        scene.remove(animationObjects.poolingMaps);
        animationObjects.poolingMaps = null;
    }

    // Remove second convolution objects if any
    if (animationObjects.secondConvMaps) {
        scene.remove(animationObjects.secondConvMaps);
        animationObjects.secondConvMaps = null;
    }
    if (animationObjects.secondPoolingMaps) {
        scene.remove(animationObjects.secondPoolingMaps);
        animationObjects.secondPoolingMaps = null;
    }

    // Start new edge detection pipeline
    startEdgeDetectionPipeline();
}

// Start detailed convolution animation
function startDetailedConvolution() {
    // Position kernel overlay at top-left of input image
    const inputImage = animationObjects.inputImage;
    const kernelOverlay = animationObjects.kernelOverlay;

    if (!inputImage || !kernelOverlay) {
        console.error('Input image or kernel overlay not found');
        return;
    }

    // Input image is at (-25, 0, 0) with rotation -Math.PI/2 (facing right)
    // Image size is 8x10 (width x height)
    // Kernel overlay size is 2x2
    // Calculate positions for scanning

    // Start position (top-left relative to image local coordinates)
    // Since image is rotated -90 degrees around Y axis, local X is image width, local Z is image height
    const startX = inputImage.position.x; // Image center X
    const startY = inputImage.position.y; // Image center Y
    const startZ = inputImage.position.z; // Image center Z

    // Image dimensions in local coordinates (after rotation)
    // Width = 8 along local X? Actually need to think about coordinate system
    // For simplicity, we'll move kernel overlay in world coordinates

    // Reset kernel overlay position to top-left of image
    kernelOverlay.position.set(startX, startY, startZ);
    // Adjust for top-left corner (image extends 4 units left/right, 5 units up/down in local coords)
    // Since image faces right (positive X), local Z is up/down, local Y is forward/backward
    // Actually Three.js plane geometry: width along X, height along Y, facing positive Z
    // But we rotated -90 around Y, so now width along Z, height along Y, facing positive X

    // This is getting complex. For now, use simple animation without precise positioning
    updateStepDescription('卷积核定位到图像左上角，准备开始卷积...');

    // Start convolution scanning after a delay
    setTimeout(() => {
        performConvolutionStep();
    }, getAnimationDelay(1000));
}

// Perform a single convolution step
function performConvolutionStep() {
    const state = animationState.extracting;

    // Check if we've completed all steps
    if (state.convStepY >= CONV_KERNEL_STEPS_Y) {
        // Finished scanning this layer
        if (state.currentStep === 1) {
            // Finish first convolution, move to pooling
            updateStepDescription('第一次卷积完成！特征图已生成。');
            state.currentStep = 2; // Move to pooling
            setTimeout(() => {
                startDetailedPooling();
            }, getAnimationDelay(1000));
        } else if (state.currentStep === 3) {
            // Finish second convolution
            updateStepDescription('第二次卷积完成！深层特征图已生成。');
            state.currentStep = 4; // Move to second pooling
            setTimeout(() => {
                startDetailedPooling();
            }, getAnimationDelay(1000));
        }
        return;
    }

    // Calculate position in grid
    const stepSize = 1.0; // Distance between steps

    // Update kernel overlay position
    const kernelOverlay = animationObjects.kernelOverlay;
    const inputImage = animationObjects.inputImage;

    if (kernelOverlay && inputImage) {
        // Move kernel overlay (simplified animation)
        const offsetX = state.convStepX * stepSize;
        const offsetZ = state.convStepY * stepSize;

        // Position relative to image center
        kernelOverlay.position.x = inputImage.position.x + offsetX - 3;
        kernelOverlay.position.z = inputImage.position.z + offsetZ - 2.5;

        // Step 1: Kernel highlight flash (one strong flash)
        // Change color to bright red for highlight
        const originalKernelColor = kernelOverlay.material.color.clone();
        kernelOverlay.material.color.set(0xff4444); // Brighter red
        kernelOverlay.material.needsUpdate = true;

        flashObject(kernelOverlay, 1, getAnimationDelay(400), () => {
            // Restore original color
            kernelOverlay.material.color.copy(originalKernelColor);
            kernelOverlay.material.needsUpdate = true;

            // Simulate data flow to feature map
            const convLayer = animationObjects.convLayers[state.convLayer];
            if (convLayer && convLayer.redBoxes.length > 0) {
                // Use first red box for simplicity (matches "first feature map")
                const redBoxIndex = Math.min(state.convStepX + state.convStepY * CONV_KERNEL_STEPS_X, convLayer.redBoxes.length - 1);
                const redBox = convLayer.redBoxes[redBoxIndex];
                const dashedLine = convLayer.dashedLines.length > 0 ? convLayer.dashedLines[0] : null;

                if (redBox) {
                    // Step 2: Flash dashed line and create light dot flow simultaneously
                    let dashedLineCompleted = false;
                    let dotFlowCompleted = false;

                    function checkBothCompleted() {
                        if (dashedLineCompleted && dotFlowCompleted) {
                            // Step 3: Flash red box and create pattern
                            flashObject(redBox, 1, getAnimationDelay(300), () => {
                                // Create pattern inside red box
                                const patternType = state.convLayer === 0 ? 'abstract' : 'abstract';
                                createPatternInBox(redBox, patternType, state.convLayer);

                                // Mark this feature map cell as filled
                                if (!state.featureMapFilled[state.convStepX + state.convStepY * CONV_KERNEL_STEPS_X]) {
                                    state.featureMapFilled[state.convStepX + state.convStepY * CONV_KERNEL_STEPS_X] = true;

                                    // Move to next position
                                    state.convStepX++;
                                    if (state.convStepX >= CONV_KERNEL_STEPS_X) {
                                        state.convStepX = 0;
                                        state.convStepY++;
                                        updateStepDescription('卷积核换行，继续扫描...');
                                    }

                                    // Continue to next step
                                    setTimeout(() => {
                                        performConvolutionStep();
                                    }, getAnimationDelay(CONV_STEP_DELAY));
                                }
                            });
                        }
                    }

                    // Flash dashed line (2 times)
                    if (dashedLine) {
                        flashDashedLine(dashedLine, 2, getAnimationDelay(200), () => {
                            dashedLineCompleted = true;
                            checkBothCompleted();
                        });
                    } else {
                        dashedLineCompleted = true;
                        checkBothCompleted();
                    }

                    // Create light dot flow along the path
                    createLightDotFlow(
                        kernelOverlay.position,
                        redBox.position,
                        () => {
                            dotFlowCompleted = true;
                            checkBothCompleted();
                        }
                    );
                } else {
                    // Fallback: just continue
                    state.convStepX++;
                    if (state.convStepX >= CONV_KERNEL_STEPS_X) {
                        state.convStepX = 0;
                        state.convStepY++;
                    }
                    setTimeout(() => {
                        performConvolutionStep();
                    }, getAnimationDelay(CONV_STEP_DELAY));
                }
            } else {
                // Fallback: just continue
                state.convStepX++;
                if (state.convStepX >= CONV_KERNEL_STEPS_X) {
                    state.convStepX = 0;
                    state.convStepY++;
                }
                setTimeout(() => {
                    performConvolutionStep();
                }, getAnimationDelay(CONV_STEP_DELAY));
            }
        });
    }
}

// Start detailed pooling animation
function startDetailedPooling() {
    const state = animationState.extracting;

    if (state.currentStep === 2) {
        updateStepDescription('开始第一次池化：2x2红色小格闪烁...');
        // First pooling
        performPoolingStep(0);
    } else if (state.currentStep === 4) {
        updateStepDescription('开始第二次池化：深层特征压缩为更抽象表示...');
        // Second pooling
        performPoolingStep(1);
    }
}

// Perform pooling step
function performPoolingStep(layerIndex) {
    // Simplified pooling animation
    const poolLayer = animationObjects.poolLayers[layerIndex];
    const convLayer = animationObjects.convLayers[layerIndex];

    if (!poolLayer || !convLayer) {
        // Move to next step
        const state = animationState.extracting;
        if (state.currentStep === 2) {
            state.currentStep = 3; // Move to second convolution
            updateStepDescription('第一次池化完成！开始第二次卷积...');
            // Reset convolution state for second layer
            state.convStepX = 0;
            state.convStepY = 0;
            state.convLayer = 1;
            setTimeout(() => {
                performConvolutionStep();
            }, getAnimationDelay(1000));
        } else if (state.currentStep === 4) {
            state.currentStep = 5; // Finished extraction
            updateStepDescription('特征提取完成！点击"处理特征"继续。');
            currentStep = 0;
            enableAllButtons();
        }
        return;
    }

    // Animate pooling for each feature map (parallel, fast completion)
    let completed = 0;
    const total = Math.min(convLayer.redBoxes.length, poolLayer.blueBoxes.length);

    // Create dashed lines for pooling animation
    const dashedLines = [];
    for (let i = 0; i < total; i++) {
        const redBox = convLayer.redBoxes[i];
        const blueBox = poolLayer.blueBoxes[i];
        if (redBox && blueBox) {
            // Create dashed line from red box to blue box
            const dashedLine = createDashedLine(
                redBox.position.x + 0.5, redBox.position.y, redBox.position.z,
                blueBox.position.x, blueBox.position.y, blueBox.position.z,
                COLORS.dashedLine
            );
            scene.add(dashedLine);
            dashedLines.push(dashedLine);
        }
    }

    // Animation for each feature map (almost parallel with small stagger)
    for (let i = 0; i < total; i++) {
        setTimeout(() => {
            const redBox = convLayer.redBoxes[i];
            const blueBox = poolLayer.blueBoxes[i];
            const dashedLine = dashedLines[i];

            if (redBox && blueBox) {
                // Step 1: Flash red box (2x2 red grid) - flash 2 times
                flashObject(redBox, 2, getAnimationDelay(250), () => {
                    // Step 2: Flash dashed line and create light dot flow simultaneously
                    let lineCompleted = false;
                    let dotCompleted = false;

                    function checkBothCompleted() {
                        if (lineCompleted && dotCompleted) {
                            // Step 3: Apply blurred effect to pooling map
                            createBlurredEffect(poolLayer.poolingMaps[i]);

                            // Flash blue box briefly
                            flashObject(blueBox, 1, getAnimationDelay(200), () => {
                                completed++;
                                if (completed === total) {
                                    // Remove dashed lines
                                    dashedLines.forEach(line => {
                                        if (line && line.parent) {
                                            scene.remove(line);
                                        }
                                    });

                                    // All pooling animations complete
                                    const state = animationState.extracting;
                                    if (state.currentStep === 2) {
                                        state.currentStep = 3; // Move to second convolution
                                        updateStepDescription('第一次池化完成！开始第二次卷积...');
                                        // Reset convolution state for second layer
                                        state.convStepX = 0;
                                        state.convStepY = 0;
                                        state.convLayer = 1;
                                        setTimeout(() => {
                                            performConvolutionStep();
                                        }, getAnimationDelay(800));
                                    } else if (state.currentStep === 4) {
                                        state.currentStep = 5; // Finished extraction
                                        updateStepDescription('特征提取完成！点击"处理特征"继续。');
                                        currentStep = 0;
                                        enableAllButtons();
                                    }
                                }
                            });
                        }
                    }

                    // Flash dashed line
                    if (dashedLine) {
                        flashDashedLine(dashedLine, 2, getAnimationDelay(200), () => {
                            lineCompleted = true;
                            checkBothCompleted();
                        });
                    } else {
                        lineCompleted = true;
                        checkBothCompleted();
                    }

                    // Create light dot flow from red box to blue box
                    createLightDotFlow(
                        redBox.position,
                        blueBox.position,
                        () => {
                            dotCompleted = true;
                            checkBothCompleted();
                        }
                    );
                });
            } else {
                completed++;
                if (completed === total) {
                    // Fallback completion
                    const state = animationState.extracting;
                    if (state.currentStep === 2) {
                        state.currentStep = 3;
                        setTimeout(() => {
                            performConvolutionStep();
                        }, getAnimationDelay(800));
                    } else if (state.currentStep === 4) {
                        state.currentStep = 5;
                        currentStep = 0;
                        enableAllButtons();
                    }
                }
            }
        }, i * getAnimationDelay(100)); // Very small stagger for near-parallel animation
    }
}

// Start extraction features animation (legacy, calls detailed version)
function startExtractFeatures() {
    if (currentStep !== 0) return;

    currentStep = 1;
    updateStepDescription('开始第一次卷积：卷积核高亮闪烁，红色小框内出现边缘图案...');
    disableButtonsExcept('extract-features');

    // Start convolution animation
    animateConvolution(0, 0, function() {
        updateStepDescription('卷积核向右移动，重复卷积操作...');
        animateConvolutionSequence();
    });
}

// Animate a single convolution
function animateConvolution(layerIndex, positionIndex, callback) {
    const layer = animationObjects.convLayers[layerIndex];
    if (!layer) return;

    // Flash kernel
    flashObject(layer.kernel, 2, getAnimationDelay(500), function() {
        // Flash red box and dashed line
        if (layer.redBoxes[positionIndex]) {
            flashObject(layer.redBoxes[positionIndex], 2, getAnimationDelay(500), function() {
                if (layer.dashedLines[positionIndex]) {
                    flashObject(layer.dashedLines[positionIndex], 1, getAnimationDelay(500), callback);
                } else {
                    if (callback) callback();
                }
            });
        } else {
            if (callback) callback();
        }
    });
}

// Animate convolution sequence across the image
function animateConvolutionSequence() {
    // Simplified animation for demo
    // In a full implementation, this would animate kernel moving across image

    setTimeout(function() {
        updateStepDescription('完成第一次卷积，开始池化...');

        // Animate pooling
        animatePooling(0, 0, function() {
            updateStepDescription('完成第一次池化，开始第二次卷积和池化...');

            // Second convolution and pooling
            setTimeout(function() {
                animateConvolution(1, 0, function() {
                    animatePooling(1, 0, function() {
                        updateStepDescription('特征提取完成！点击"处理特征"继续。');
                        currentStep = 0;
                        enableAllButtons();
                    });
                });
            }, getAnimationDelay(1000));
        });
    }, getAnimationDelay(2000));
}

// Animate pooling
function animatePooling(layerIndex, positionIndex, callback) {
    const poolLayer = animationObjects.poolLayers[layerIndex];
    const convLayer = animationObjects.convLayers[layerIndex];

    if (!poolLayer || !convLayer) return;

    // Flash red box from feature map
    if (convLayer.redBoxes[positionIndex]) {
        flashObject(convLayer.redBoxes[positionIndex], 2, getAnimationDelay(500), function() {
            // Create data flow arrow
            createDataFlow(
                convLayer.featureMaps[positionIndex].position,
                poolLayer.poolingMaps[positionIndex].position,
                function() {
                    // Flash blue box in pooling map
                    if (poolLayer.blueBoxes[positionIndex]) {
                        flashObject(poolLayer.blueBoxes[positionIndex], 2, getAnimationDelay(500), callback);
                    } else {
                        if (callback) callback();
                    }
                }
            );
        });
    } else {
        if (callback) callback();
    }
}

// Create data flow animation between two points
function createDataFlow(fromPos, toPos, callback) {
    // Create arrow geometry
    const direction = new THREE.Vector3().subVectors(toPos, fromPos);
    const length = direction.length();
    const arrowGeometry = new THREE.ConeGeometry(0.2, 0.5, 8);
    const arrowMaterial = new THREE.MeshBasicMaterial({ color: COLORS.dataFlow });
    const arrow = new THREE.Mesh(arrowGeometry, arrowMaterial);

    // Position arrow at start
    arrow.position.copy(fromPos);

    // Rotate arrow to point in direction
    arrow.lookAt(toPos);
    arrow.rotateX(Math.PI / 2);

    scene.add(arrow);
    dataFlows.push(arrow);

    // Animate arrow moving from start to end
    const startTime = Date.now();
    const duration = getAnimationDelay(1000);

    function animateArrow() {
        const elapsed = Date.now() - startTime;
        const progress = Math.min(elapsed / duration, 1);

        // Calculate position along path
        const currentPos = new THREE.Vector3().lerpVectors(fromPos, toPos, progress);
        arrow.position.copy(currentPos);

        // Change opacity
        arrowMaterial.opacity = 1 - progress * 0.5;

        if (progress < 1) {
            requestAnimationFrame(animateArrow);
        } else {
            // Remove arrow after animation
            scene.remove(arrow);
            const index = dataFlows.indexOf(arrow);
            if (index > -1) {
                dataFlows.splice(index, 1);
            }

            if (callback) callback();
        }
    }

    animateArrow();
}

// Flash an object (change opacity)
function flashObject(object, times, interval, callback) {
    let count = 0;
    const originalOpacity = object.material.opacity || 1;

    function flash() {
        if (count >= times * 2) {
            object.material.opacity = originalOpacity;
            if (object.material.needsUpdate) object.material.needsUpdate = true;
            if (callback) callback();
            return;
        }

        object.material.opacity = (count % 2 === 0) ? 1 : 0.2;
        if (object.material.needsUpdate) object.material.needsUpdate = true;

        count++;
        setTimeout(flash, interval);
    }

    flash();
}

// Start processing features animation
function startProcessFeatures() {
    if (currentStep !== 0 || edgeDetectionState.isActive || secondConvState.isActive) return;

    currentStep = 2;
    updateStepDescription('开始处理特征：输入层激活 - 每个特征图片对应一个神经元，虚线箭头连接显示特征权重...');
    disableButtonsExcept('process-features');
    showProbabilityDisplay();

    // Animate neural network processing
    animateNeuralNetwork();
}

// Animate neural network processing
function animateNeuralNetwork() {
    const network = animationObjects.neuralNetwork;
    if (!network) return;

    // Step 1: Activate input neurons with hints
    updateStepDescription('输入层激活 - 显示特征标签...');
    activateNeuronsWithHints(network.inputNeurons, function() {
        // Step 2: Activate first hidden layer with hints
        updateStepDescription('第一层处理：褐色圆、蓝圆环和特征神经元激活...');
        activateNeuronsWithHints(network.hiddenNeurons1, function() {
            // Step 3: Activate second hidden layer with hints
            updateStepDescription('第二层处理：眼睛和猫特征神经元激活 - 显示图片...');
            activateNeuronsWithHints(network.hiddenNeurons2, function() {
                // Step 4: Final classification
                updateStepDescription('分类输出...');
                updateProbabilities();

                // Activate output neurons with hints
                activateNeuronsWithHints(network.outputNeurons, function() {
                    updateStepDescription('特征处理完成！');
                    currentStep = 0;
                    enableAllButtons();
                });
            }, true);
        });
    });
}



// Flash multiple neurons
function flashNeurons(neurons, callback) {
    let completed = 0;

    neurons.forEach(neuron => {
        flashObject(neuron, 2, getAnimationDelay(300), function() {
            completed++;
            if (completed === neurons.length && callback) {
                callback();
            }
        });
    });
}

// Activate neurons sequentially with hints
function activateNeuronsWithHints(neurons, callback, persistHints = false) {
    let index = 0;

    function activateNextNeuron() {
        if (index >= neurons.length) {
            if (callback) callback();
            return;
        }

        const neuron = neurons[index];

        // Show activation hints
        const hints = showNeuronActivation(neuron);

        // Flash the neuron
        flashObject(neuron, 2, getAnimationDelay(300), function() {
            // Remove hints after flashing unless persistHints is true
            if (!persistHints) {
                removeActivationHints(hints);
            }

            // Move to next neuron after a short delay
            index++;
            setTimeout(activateNextNeuron, getAnimationDelay(500));
        });
    }

    activateNextNeuron();
}

// Update probability display
function updateProbabilities() {
    // Set probabilities - first time with cat NOT being max (intentionally wrong)
    const probabilities = {
        cat: 20,
        dog: 15,
        dolphin: 30,
        elephant: 35
    };

    // Animate probability bars
    animateProbabilityBar('cat-prob', 'cat-value', probabilities.cat);
    animateProbabilityBar('dog-prob', 'dog-value', probabilities.dog);
    animateProbabilityBar('dolphin-prob', 'dolphin-value', probabilities.dolphin);
    animateProbabilityBar('elephant-prob', 'elephant-value', probabilities.elephant);
}

// Animate a single probability bar
function animateProbabilityBar(barId, valueId, targetPercent) {
    const bar = document.getElementById(barId);
    const value = document.getElementById(valueId);

    let currentPercent = 0;
    const duration = 1500;
    const startTime = Date.now();

    function animate() {
        const elapsed = Date.now() - startTime;
        const progress = Math.min(elapsed / duration, 1);

        // Easing function
        const easeProgress = 1 - Math.pow(1 - progress, 3);
        currentPercent = easeProgress * targetPercent;

        bar.style.width = currentPercent + '%';
        value.textContent = Math.round(currentPercent) + '%';

        if (progress < 1) {
            requestAnimationFrame(animate);
        }
    }

    animate();
}

// Start adjust parameters animation
function startAdjustParams() {
    if (currentStep !== 0 || edgeDetectionState.isActive || secondConvState.isActive) return;

    currentStep = 3;
    updateStepDescription('开始重新调整参数：输出层的三个神经元闪烁两下，参数值随机变化...');
    disableButtonsExcept('adjust-params');

    // Animate parameter adjustment
    animateParameterAdjustment();
}

// Animate parameter adjustment
function animateParameterAdjustment() {
    const network = animationObjects.neuralNetwork;
    if (!network) return;

    // Step 1: Activate output neurons with hints
    activateNeuronsWithHints(network.outputNeurons, function() {
        updateStepDescription('输出层神经元闪烁两下，参数值随机变化...');

        // Save original weights and randomize weights for connections to output neurons
        network.connections.forEach(conn => {
            if (network.outputNeurons.includes(conn.neuron2)) {
                const originalWeight = parseFloat(conn.weight);
                const newWeight = (Math.random() * 20 - 10).toFixed(1);
                conn.weight = newWeight;
                // Update weight label with color based on change
                if (conn.label) {
                    const color = parseFloat(newWeight) > originalWeight ? 0x00ff00 : 0xff0000;
                    updateTextLabel(conn.label, newWeight, color);
                }
            }
        });

        // Step 2: Activate second hidden layer neurons with hints
        setTimeout(function() {
            updateStepDescription('第二隐藏层神经元闪烁，参数值随机变化...');
            activateNeuronsWithHints(network.hiddenNeurons2, function() {
                // Adjust weights from first hidden layer to second hidden layer
                network.connections.forEach(conn => {
                    if (network.hiddenNeurons2.includes(conn.neuron2) && network.hiddenNeurons1.includes(conn.neuron1)) {
                        const originalWeight = parseFloat(conn.weight);
                        const newWeight = (Math.random() * 20 - 10).toFixed(1);
                        conn.weight = newWeight;
                        if (conn.label) {
                            const color = parseFloat(newWeight) > originalWeight ? 0x00ff00 : 0xff0000;
                            updateTextLabel(conn.label, newWeight, color);
                        }
                    }
                });

                // Step 3: Activate first hidden layer neurons with hints
                setTimeout(function() {
                    updateStepDescription('第一隐藏层神经元闪烁，参数值随机变化...');
                    activateNeuronsWithHints(network.hiddenNeurons1, function() {
                        // Adjust weights from input layer to first hidden layer
                        network.connections.forEach(conn => {
                            if (network.hiddenNeurons1.includes(conn.neuron2) && network.inputNeurons.includes(conn.neuron1)) {
                                const originalWeight = parseFloat(conn.weight);
                                const newWeight = (Math.random() * 20 - 10).toFixed(1);
                                conn.weight = newWeight;
                                if (conn.label) {
                                    const color = parseFloat(newWeight) > originalWeight ? 0x00ff00 : 0xff0000;
                                    updateTextLabel(conn.label, newWeight, color);
                                }
                            }
                        });

                        // Create wide arrow animation (from right to left)
                        // createWideArrowAnimation(); // 已移除红色箭头

                        // Flash pooling layers backward
                        flashLayersBackward(function() {
                            // Update probabilities to make cat the maximum
                            const probabilities = {
                                cat: 50,
                                dog: 10,
                                dolphin: 15,
                                elephant: 25
                            };
                            animateProbabilityBar('cat-prob', 'cat-value', probabilities.cat);
                            animateProbabilityBar('dog-prob', 'dog-value', probabilities.dog);
                            animateProbabilityBar('dolphin-prob', 'dolphin-value', probabilities.dolphin);
                            animateProbabilityBar('elephant-prob', 'elephant-value', probabilities.elephant);

                            updateStepDescription('参数调整完成！概率已调整：猫50%，狗10%，海豚15%，大象25%。');
                            currentStep = 0;
                            enableAllButtons();
                        });
                    });
                }, getAnimationDelay(1000));
            }, true);
        }, getAnimationDelay(1000));
    });
}

// Create wide arrow animation from right to left
// 此函数已禁用，红色箭头已移除
function createWideArrowAnimation() {
    // 红色箭头已移除，此函数不再执行任何操作
    return;
}

// Flash layers in backward order
function flashLayersBackward(callback) {
    // Flash second pooling layer
    if (animationObjects.poolLayers && animationObjects.poolLayers[1]) {
        const poolLayer = animationObjects.poolLayers[1];
        flashObjects(poolLayer.poolingMaps, function() {
            // Flash second convolution layer
            if (animationObjects.convLayers && animationObjects.convLayers[1]) {
                const convLayer = animationObjects.convLayers[1];
                flashObjects(convLayer.featureMaps, function() {
                    // Flash first pooling layer
                    if (animationObjects.poolLayers && animationObjects.poolLayers[0]) {
                        const poolLayer1 = animationObjects.poolLayers[0];
                        flashObjects(poolLayer1.poolingMaps, function() {
                            // Flash first convolution layer
                            if (animationObjects.convLayers && animationObjects.convLayers[0]) {
                                const convLayer1 = animationObjects.convLayers[0];
                                flashObjects(convLayer1.featureMaps, function() {
                                    // Flash kernel
                                    flashObject(convLayer1.kernel, 2, getAnimationDelay(300), callback);
                                });
                            } else {
                                if (callback) callback();
                            }
                        });
                    } else {
                        if (callback) callback();
                    }
                });
            } else {
                if (callback) callback();
            }
        });
    } else {
        if (callback) callback();
    }
}


// Flash multiple objects
function flashObjects(objects, callback) {
    if (!objects || objects.length === 0) {
        if (callback) callback();
        return;
    }

    let completed = 0;

    objects.forEach(obj => {
        flashObject(obj, 2, getAnimationDelay(200), function() {
            completed++;
            if (completed === objects.length && callback) {
                callback();
            }
        });
    });
}

// Reset visualization
function resetVisualization() {
    // Cancel any ongoing animations
    if (animationId) {
        cancelAnimationFrame(animationId);
    }

    // Reset Tween.js
    TWEEN.removeAll();

    // Reset UI
    currentStep = 0;
    updateStepDescription('点击"提取特征"按钮开始卷积和池化过程');
    enableAllButtons();
    hideProbabilityDisplay();

    // Reset probability bars
    resetProbabilityBars();

    // Clear data flows
    dataFlows.forEach(flow => {
        scene.remove(flow);
    });
    dataFlows = [];

    // Reset neuron image sprites opacity to 0
    neurons.forEach(neuron => {
        if (neuron.imageSprite && neuron.imageSprite.material) {
            neuron.imageSprite.material.opacity = 0;
            neuron.imageSprite.material.transparent = true;
            neuron.imageSprite.material.needsUpdate = true;
        }
    });

    // Clear second convolution objects
    if (animationObjects.secondConvMaps) {
        scene.remove(animationObjects.secondConvMaps);
        animationObjects.secondConvMaps = null;
    }
    if (animationObjects.secondPoolingMaps) {
        scene.remove(animationObjects.secondPoolingMaps);
        animationObjects.secondPoolingMaps = null;
    }

    // Reset second convolution state
    secondConvState.isActive = false;
    secondConvState.currentStep = 0;
    secondConvState.inputPoolingMaps = [];
    secondConvState.convMaps = [];
    secondConvState.poolingMaps = [];
    secondConvState.convMapData = [];
    secondConvState.secondPoolingMapData = [];
    secondConvState.currentInputMap = 0;
    secondConvState.currentKernel = 0;
    secondConvState.convScanX = 0;
    secondConvState.convScanY = 0;
    secondConvState.poolScanX = 0;
    secondConvState.poolScanY = 0;
    secondConvState.secondPoolingCompleted = false;

    // Reset edge detection state
    edgeDetectionState.isActive = false;
    edgeDetectionState.currentStep = 0;
    edgeDetectionState.scanPosition = { x: 0, y: 0 };
    edgeDetectionState.featureMapsGenerated = false;
    edgeDetectionState.poolingCompleted = false;
    // Clear feature map grids
    if (edgeDetectionState.horizontalFeatureMap.grid) {
        scene.remove(edgeDetectionState.horizontalFeatureMap.grid);
        edgeDetectionState.horizontalFeatureMap.grid = null;
        edgeDetectionState.horizontalFeatureMap.cells = null;
    }
    if (edgeDetectionState.verticalFeatureMap.grid) {
        scene.remove(edgeDetectionState.verticalFeatureMap.grid);
        edgeDetectionState.verticalFeatureMap.grid = null;
        edgeDetectionState.verticalFeatureMap.cells = null;
    }
    // Clear pooling maps
    edgeDetectionState.poolingMaps = [];

    // Restart animation loop
    animate();
}

// Reset probability bars
function resetProbabilityBars() {
    const probabilities = ['cat', 'dog', 'dolphin', 'elephant'];
    probabilities.forEach(animal => {
        const bar = document.getElementById(`${animal}-prob`);
        const value = document.getElementById(`${animal}-value`);
        if (bar) bar.style.width = '0%';
        if (value) value.textContent = '0%';
    });
}

// Show probability display
function showProbabilityDisplay() {
    const display = document.getElementById('probability-display');
    display.classList.remove('hidden');
}

// Hide probability display
function hideProbabilityDisplay() {
    const display = document.getElementById('probability-display');
    display.classList.add('hidden');
}

// Update step description
function updateStepDescription(text) {
    const stepDesc = document.getElementById('step-description');
    stepDesc.innerHTML = `<p>${text}</p>`;

    const currentStepElem = document.getElementById('current-step');
    if (currentStep === 1) {
        currentStepElem.textContent = '特征提取';
    } else if (currentStep === 2) {
        currentStepElem.textContent = '特征处理';
    } else if (currentStep === 3) {
        currentStepElem.textContent = '参数调整';
    } else {
        currentStepElem.textContent = '等待开始';
    }
}

// Disable all buttons except the specified one
function disableButtonsExcept(exceptId) {
    const buttons = document.querySelectorAll('.btn');
    buttons.forEach(button => {
        if (button.id !== exceptId && button.id !== 'reset') {
            button.disabled = true;
        }
    });
}

// Enable all buttons
function enableAllButtons() {
    const buttons = document.querySelectorAll('.btn');
    buttons.forEach(button => {
        button.disabled = false;
    });
}

// Create light dot flow along dashed line (for convolution animation)
function createLightDotFlow(fromPos, toPos, callback) {
    // Create small sphere for light dot
    const dotGeometry = new THREE.SphereGeometry(0.1, 8, 8);
    const dotMaterial = new THREE.MeshBasicMaterial({
        color: 0xffff00, // Yellow light dot
        transparent: true,
        opacity: 0.8
    });
    const dot = new THREE.Mesh(dotGeometry, dotMaterial);
    dot.position.copy(fromPos);
    scene.add(dot);
    dataFlows.push(dot);

    // Animate dot moving from start to end
    const startTime = Date.now();
    const duration = getAnimationDelay(800);

    function animateDot() {
        const elapsed = Date.now() - startTime;
        const progress = Math.min(elapsed / duration, 1);

        // Calculate position along path
        const currentPos = new THREE.Vector3().lerpVectors(fromPos, toPos, progress);
        dot.position.copy(currentPos);

        // Pulsing effect: scale and opacity change
        const pulseScale = 1 + 0.5 * Math.sin(progress * Math.PI * 4);
        dot.scale.set(pulseScale, pulseScale, pulseScale);
        dotMaterial.opacity = 0.8 * (1 - progress * 0.7);

        if (progress < 1) {
            requestAnimationFrame(animateDot);
        } else {
            // Remove dot after animation
            scene.remove(dot);
            const index = dataFlows.indexOf(dot);
            if (index > -1) {
                dataFlows.splice(index, 1);
            }

            if (callback) callback();
        }
    }

    animateDot();
}

// Flash dashed line
function flashDashedLine(dashedLine, times, interval, callback) {
    if (!dashedLine || !dashedLine.material) {
        if (callback) callback();
        return;
    }

    let count = 0;
    const originalColor = dashedLine.material.color.clone();
    const highlightColor = new THREE.Color(0xffff00); // Yellow for highlight

    function flash() {
        if (count >= times * 2) {
            dashedLine.material.color.copy(originalColor);
            if (dashedLine.material.needsUpdate) dashedLine.material.needsUpdate = true;
            if (callback) callback();
            return;
        }

        dashedLine.material.color.copy(count % 2 === 0 ? highlightColor : originalColor);
        if (dashedLine.material.needsUpdate) dashedLine.material.needsUpdate = true;

        count++;
        setTimeout(flash, interval);
    }

    flash();
}

// Create pattern inside red box (edge, texture, etc.)
function createPatternInBox(box, patternType, layer) {
    if (!box || !box.geometry) return null;

    // Create canvas texture for pattern
    const canvas = document.createElement('canvas');
    const ctx = canvas.getContext('2d');
    canvas.width = 64;
    canvas.height = 64;

    // Clear canvas
    ctx.fillStyle = 'rgba(255, 0, 0, 0.3)'; // Semi-transparent red background
    ctx.fillRect(0, 0, canvas.width, canvas.height);

    // Draw pattern based on type and layer
    ctx.strokeStyle = '#ffffff';
    ctx.lineWidth = 2;
    ctx.fillStyle = '#ffffff';

    if (patternType === 'edge') {
        // Simple edge pattern (horizontal or vertical line)
        if (Math.random() > 0.5) {
            // Horizontal edge
            ctx.beginPath();
            ctx.moveTo(0, canvas.height/2);
            ctx.lineTo(canvas.width, canvas.height/2);
            ctx.stroke();
        } else {
            // Vertical edge
            ctx.beginPath();
            ctx.moveTo(canvas.width/2, 0);
            ctx.lineTo(canvas.width/2, canvas.height);
            ctx.stroke();
        }
    } else if (patternType === 'texture') {
        // Simple texture pattern (dots or lines)
        for (let i = 0; i < 5; i++) {
            const x = Math.random() * canvas.width;
            const y = Math.random() * canvas.height;
            const size = 2 + Math.random() * 4;
            ctx.beginPath();
            ctx.arc(x, y, size, 0, Math.PI * 2);
            ctx.fill();
        }
    } else if (patternType === 'abstract') {
        // Abstract pattern for deep features
        // Layer 0: simple patterns
        if (layer === 0) {
            // First convolution layer: edges and simple textures
            const pattern = Math.floor(Math.random() * 3);
            if (pattern === 0) {
                // Diagonal lines
                ctx.beginPath();
                ctx.moveTo(0, 0);
                ctx.lineTo(canvas.width, canvas.height);
                ctx.stroke();
                ctx.beginPath();
                ctx.moveTo(canvas.width, 0);
                ctx.lineTo(0, canvas.height);
                ctx.stroke();
            } else if (pattern === 1) {
                // Cross pattern
                ctx.beginPath();
                ctx.moveTo(canvas.width/2, 0);
                ctx.lineTo(canvas.width/2, canvas.height);
                ctx.stroke();
                ctx.beginPath();
                ctx.moveTo(0, canvas.height/2);
                ctx.lineTo(canvas.width, canvas.height/2);
                ctx.stroke();
            } else {
                // Dotted pattern
                for (let i = 0; i < 8; i++) {
                    const x = 8 + i * 8;
                    const y = 8 + (i % 4) * 12;
                    ctx.beginPath();
                    ctx.arc(x, y, 3, 0, Math.PI * 2);
                    ctx.fill();
                }
            }
        } else {
            // Second convolution layer: more abstract patterns (eyes, fur, whiskers)
            const pattern = Math.floor(Math.random() * 4);
            if (pattern === 0) {
                // Eye-like pattern (circle)
                ctx.beginPath();
                ctx.arc(canvas.width/2, canvas.height/2, 15, 0, Math.PI * 2);
                ctx.stroke();
                ctx.beginPath();
                ctx.arc(canvas.width/2, canvas.height/2, 5, 0, Math.PI * 2);
                ctx.fill();
            } else if (pattern === 1) {
                // Fur texture (multiple short lines)
                for (let i = 0; i < 10; i++) {
                    const x = Math.random() * canvas.width;
                    const y = Math.random() * canvas.height;
                    const length = 5 + Math.random() * 10;
                    const angle = Math.random() * Math.PI;
                    ctx.beginPath();
                    ctx.moveTo(x, y);
                    ctx.lineTo(x + Math.cos(angle) * length, y + Math.sin(angle) * length);
                    ctx.stroke();
                }
            } else if (pattern === 2) {
                // Whisker pattern (long curved lines)
                for (let i = 0; i < 3; i++) {
                    const y = canvas.height/2 + (i - 1) * 10;
                    ctx.beginPath();
                    ctx.moveTo(10, y);
                    ctx.quadraticCurveTo(canvas.width/2, y - 5 + Math.random() * 10, canvas.width - 10, y);
                    ctx.stroke();
                }
            } else {
                // Color blob
                ctx.fillStyle = '#ffffff';
                ctx.beginPath();
                ctx.ellipse(canvas.width/2, canvas.height/2, 20, 15, 0, 0, Math.PI * 2);
                ctx.fill();
            }
        }
    }

    // Create texture from canvas
    const texture = new THREE.CanvasTexture(canvas);
    texture.needsUpdate = true;

    // Create plane with pattern texture
    const patternGeometry = new THREE.PlaneGeometry(0.9, 0.9); // Slightly smaller than box
    const patternMaterial = new THREE.MeshBasicMaterial({
        map: texture,
        transparent: true,
        opacity: 0.8,
        side: THREE.DoubleSide
    });
    const pattern = new THREE.Mesh(patternGeometry, patternMaterial);

    // Position pattern inside the box (slightly above to avoid z-fighting)
    pattern.position.copy(box.position);
    pattern.position.y += 0.02;
    pattern.rotation.copy(box.rotation);

    scene.add(pattern);
    return pattern;
}

// Create blurred effect for pooling map
function createBlurredEffect(poolingMap) {
    if (!poolingMap || !poolingMap.material) return;

    // Change material to appear more blurry/representative
    // Increase opacity and change color to indicate compression
    poolingMap.material.opacity = 0.8;
    poolingMap.material.color.set(0x4cc9f0); // Brighter blue
    poolingMap.material.needsUpdate = true;

    // Optionally add a simple blur texture
    const canvas = document.createElement('canvas');
    const ctx = canvas.getContext('2d');
    canvas.width = 32;
    canvas.height = 32;

    // Create a blurred gradient
    const gradient = ctx.createRadialGradient(16, 16, 0, 16, 16, 16);
    gradient.addColorStop(0, 'rgba(76, 201, 240, 0.9)');
    gradient.addColorStop(1, 'rgba(76, 201, 240, 0.4)');

    ctx.fillStyle = gradient;
    ctx.fillRect(0, 0, canvas.width, canvas.height);

    // Add some noise for texture
    for (let i = 0; i < 50; i++) {
        const x = Math.random() * canvas.width;
        const y = Math.random() * canvas.height;
        const alpha = 0.1 + Math.random() * 0.2;
        ctx.fillStyle = `rgba(255, 255, 255, ${alpha})`;
        ctx.fillRect(x, y, 1, 1);
    }

    const blurTexture = new THREE.CanvasTexture(canvas);
    blurTexture.needsUpdate = true;
    poolingMap.material.map = blurTexture;
    poolingMap.material.needsUpdate = true;
}

// Start the new edge detection pipeline
function startEdgeDetectionPipeline() {
    if (edgeDetectionState.isActive) return;

    edgeDetectionState.isActive = true;
    edgeDetectionState.currentStep = 1;
    edgeDetectionState.scanPosition = { x: 0, y: 0 };
    edgeDetectionState.featureMapsGenerated = false;
    edgeDetectionState.poolingCompleted = false;

    // Reset output grid
    resetOutputGrid();

    // Hide default output grid if exists
    if (animationObjects.outputGrid) {
        animationObjects.outputGrid.visible = false;
    }

    // Create horizontal feature map grid
    createFeatureMapGrid(
        edgeDetectionState.horizontalFeatureMap.position.x,
        '水平边缘特征图',
        'horizontal'
    );

    // Start horizontal scan
    updateStepDescription('');
    edgeScanState.scanType = 'horizontal';
    edgeScanState.currentX = 0;
    edgeScanState.currentY = 0;
    edgeScanState.isScanning = true;
    edgeScanState.scanCompleted = false;

    // Set window style for horizontal scan
    setWindowStyle('horizontal');

    // Start scanning
    performEdgeDetectionScan();
}

// Perform edge detection scan (modified version)
function performEdgeDetectionScan() {
    if (!edgeScanState.isScanning) {
        // Scan completed, move to next step
        handleScanCompletion();
        return;
    }

    const { scanType, currentX, currentY } = edgeScanState;

    // Check if scan is complete (allow window to cover entire image, even partially outside)
    if (currentY >= GRID_SIZE) {
        edgeScanState.isScanning = false;
        edgeScanState.scanCompleted = true;
        handleScanCompletion();
        return;
    }

    // Ensure current position is within image bounds (window can be partially outside)
    if (currentX >= GRID_SIZE || currentY >= GRID_SIZE) {
        edgeScanState.isScanning = false;
        edgeScanState.scanCompleted = true;
        handleScanCompletion();
        return;
    }

    // Move sliding window to current position
    moveSlidingWindow(currentX, currentY);

    // Compute edge response
    const response = computeEdgeResponse(currentX, currentY, scanType);

    // Update feature map grid cell
    // Use currentX, currentY as output position (window center for visualization)
    // This allows the sliding window to cover the entire image
    const outputX = currentX; // Use current position as output for full coverage
    const outputY = currentY;
    if (scanType === 'horizontal' && edgeDetectionState.horizontalFeatureMap.cells) {
        // Only update if within feature map bounds
        if (outputX < GRID_SIZE && outputY < GRID_SIZE) {
            updateFeatureMapCell(outputX, outputY, response, edgeDetectionState.horizontalFeatureMap.cells);
        }
    } else if (scanType === 'vertical' && edgeDetectionState.verticalFeatureMap.cells) {
        // Only update if within feature map bounds
        if (outputX < GRID_SIZE && outputY < GRID_SIZE) {
            updateFeatureMapCell(outputX, outputY, response, edgeDetectionState.verticalFeatureMap.cells);
        }
    } else {
        // Fallback to original output grid
        updateOutputCell(outputX, outputY, response);
    }

    // Store feature map data based on scan type
    const cellIndex = outputY * GRID_SIZE + outputX;
    if (scanType === 'horizontal') {
        // Store horizontal feature data
        if (!edgeDetectionState.horizontalFeatureMap.data) {
            edgeDetectionState.horizontalFeatureMap.data = new Array(GRID_SIZE * GRID_SIZE);
        }
        edgeDetectionState.horizontalFeatureMap.data[cellIndex] = response;
    } else {
        // Store vertical feature data
        if (!edgeDetectionState.verticalFeatureMap.data) {
            edgeDetectionState.verticalFeatureMap.data = new Array(GRID_SIZE * GRID_SIZE);
        }
        edgeDetectionState.verticalFeatureMap.data[cellIndex] = response;
    }

    // Move to next position
    edgeScanState.currentX++;
    if (edgeScanState.currentX >= GRID_SIZE) {
        edgeScanState.currentX = 0;
        edgeScanState.currentY++;

        // Check if we just moved to an invalid row
        if (edgeScanState.currentY >= GRID_SIZE) {
            // Completed the last row, finish scanning
            edgeScanState.isScanning = false;
            edgeScanState.scanCompleted = true;
            setTimeout(() => {
                handleScanCompletion();
            }, getAnimationDelay(30));
            return;
        }
    }

    // Schedule next step with speed adjustment
    const delay = getAnimationDelay(30);
    setTimeout(() => {
        performEdgeDetectionScan();
    }, delay);
}

// Handle scan completion and move to next step
function handleScanCompletion() {
    if (edgeDetectionState.currentStep === 1) {
        // Horizontal scan completed
        edgeDetectionState.currentStep = 2;
        updateStepDescription('');

        // Move horizontal feature map grid to target position
        if (edgeDetectionState.horizontalFeatureMap.grid) {
            const targetPos = edgeDetectionState.horizontalFeatureMap.targetPosition;
            new TWEEN.Tween(edgeDetectionState.horizontalFeatureMap.grid.position)
                .to({ x: targetPos.x, y: targetPos.y, z: targetPos.z }, 1000)
                .easing(TWEEN.Easing.Quadratic.Out)
                .onComplete(() => {
                    // After moving, create vertical feature map grid
                    createFeatureMapGrid(
                        edgeDetectionState.verticalFeatureMap.position.x,
                        '垂直边缘特征图',
                        'vertical'
                    );

                    updateStepDescription('');
                    // Start vertical scan
                    edgeScanState.scanType = 'vertical';
                    edgeScanState.currentX = 0;
                    edgeScanState.currentY = 0;
                    edgeScanState.isScanning = true;
                    edgeScanState.scanCompleted = false;

                    // Set window style for vertical scan
                    setWindowStyle('vertical');

                    // Start vertical scanning
                    setTimeout(() => {
                        performEdgeDetectionScan();
                    }, getAnimationDelay(1000));
                })
                .start();
        } else {
            // Fallback: proceed without animation
            createFeatureMapGrid(
                edgeDetectionState.verticalFeatureMap.position.x,
                '垂直边缘特征图',
                'vertical'
            );
            updateStepDescription('');
            edgeScanState.scanType = 'vertical';
            edgeScanState.currentX = 0;
            edgeScanState.currentY = 0;
            edgeScanState.isScanning = true;
            edgeScanState.scanCompleted = false;
            setWindowStyle('vertical');
            setTimeout(() => {
                performEdgeDetectionScan();
            }, getAnimationDelay(1000));
        }

    } else if (edgeDetectionState.currentStep === 2) {
        // Vertical scan completed
        edgeDetectionState.currentStep = 3;
        edgeDetectionState.featureMapsGenerated = true;
        updateStepDescription('');

        // Perform pooling
        setTimeout(() => {
            performMaxPooling();
        }, getAnimationDelay(1000));
    }
}

// Perform max pooling on feature maps with 2x2 window scanning
function performMaxPooling() {
    updateStepDescription('');

    // Create pooling maps visualization
    createPoolingMapsVisualization();

    // Show pooling window
    if (animationObjects.poolingWindow) {
        animationObjects.poolingWindow.visible = true;
    }

    // Start pooling animation
    let currentPoolMap = 0;
    let poolX = 0;
    let poolY = 0;
    const poolGridSize = GRID_SIZE / 2; // 14

    function performPoolingStep() {
        if (currentPoolMap >= 4) {
            // All pooling maps completed
            edgeDetectionState.currentStep = 4;
            edgeDetectionState.poolingCompleted = true;

            // Hide pooling window
            if (animationObjects.poolingWindow) {
                animationObjects.poolingWindow.visible = false;
            }

            updateStepDescription('');

            // 池化图向Z方向移动动画
            if (edgeDetectionState.poolingMapData && edgeDetectionState.poolingMapData.length > 0) {
                edgeDetectionState.poolingMapData.forEach((poolMap, index) => {
                    if (poolMap.grid) {
                        const initialZ = poolMap.grid.position.z;
                        const targetZ = initialZ + 3; // 向正Z方向移动3个单位
                        new TWEEN.Tween(poolMap.grid.position)
                            .to({ z: targetZ }, 1500)
                            .easing(TWEEN.Easing.Quadratic.Out)
                            .delay(index * 300) // 错开动画时间
                            .start();
                    }
                });
            }

            // Check if second convolution should be started
            if (enableSecondConv) {
                // Start second convolution after a delay to let pooling maps move
                setTimeout(() => {
                    startSecondConvolution();
                }, 2000);
                // Reset currentStep and enable buttons
                // Button click handlers will check secondConvState.isActive to prevent clicks during second convolution
                currentStep = 0;
                enableAllButtons();
            } else {
                currentStep = 0;
                edgeDetectionState.isActive = false;
                enableAllButtons();
            }
            return;
        }

        // Move pooling window to current position
        movePoolingWindow(currentPoolMap, poolX, poolY);

        // Compute simulated pooling value (max of 2x2 region)
        // In real CNN, this would be max(horizontalFeatureMap[2x2 region])
        // For visualization, generate interesting patterns
        const value = computePoolingValue(currentPoolMap, poolX, poolY);

        // Update pooling map cell (center of 2x2 window)
        const poolMapData = edgeDetectionState.poolingMapData[currentPoolMap];
        if (poolMapData && poolMapData.cells) {
            const cellX = poolX; // Top-left cell of 2x2 window
            const cellY = poolY;
            const cellIndex = cellY * poolGridSize + cellX;

            if (cellIndex < poolMapData.data.length) {
                poolMapData.data[cellIndex] = value;
                updatePoolingMapCell(cellX, cellY, value, poolMapData.cells, poolGridSize);
            }
        }

        // Move to next position
        poolX++;
        if (poolX >= poolGridSize) {
            poolX = 0;
            poolY++;
            if (poolY >= poolGridSize) {
                // Current pooling map completed
                poolY = 0;
                currentPoolMap++;
                updateStepDescription('');
            }
        }

        // Schedule next step
        setTimeout(() => {
            performPoolingStep();
        }, getAnimationDelay(100));
    }

    // Start pooling animation
    setTimeout(() => {
        performPoolingStep();
    }, getAnimationDelay(500));
}

// Compute simulated pooling value for visualization
function computePoolingValue(poolMapIndex, gridX, gridY) {
    // Generate interesting patterns for visualization
    // Pattern 1: Horizontal stripes
    if (poolMapIndex === 0) {
        return Math.sin(gridY * 0.5) * 80;
    }
    // Pattern 2: Vertical stripes
    else if (poolMapIndex === 1) {
        return Math.sin(gridX * 0.5) * 80;
    }
    // Pattern 3: Diagonal pattern
    else if (poolMapIndex === 2) {
        return Math.sin((gridX + gridY) * 0.3) * 80;
    }
    // Pattern 4: Checkerboard pattern
    else {
        return ((gridX + gridY) % 2 === 0) ? 60 : -60;
    }
}

// Create a pooling map grid with 14x14 cells
function createPoolingMapGrid(positionX = 0, positionY = 2, positionZ = 0, label = '池化图') { // Position closer to cat
    const width = 4;  // Smaller than input
    const height = 5;
    const poolGridSize = GRID_SIZE / 2; // 14x14

    // Create group for grid
    const gridGroup = new THREE.Group();

    // Create base plane (semi-transparent background)
    const planeGeometry = new THREE.PlaneGeometry(width, height);
    const planeMaterial = new THREE.MeshPhongMaterial({
        color: 0x4cc9f0,
        transparent: true,
        opacity: 0.3,
        side: THREE.DoubleSide
    });
    const basePlane = new THREE.Mesh(planeGeometry, planeMaterial);
    basePlane.position.set(0, 0, 0);
    gridGroup.add(basePlane);

    // Create grid lines
    const gridMaterial = new THREE.LineBasicMaterial({
        color: 0xffffff,
        transparent: true,
        opacity: 0.5,
        side: THREE.DoubleSide
    });
    const cellWidth = width / poolGridSize;
    const cellHeight = height / poolGridSize;

    // Vertical lines
    for (let i = 0; i <= poolGridSize; i++) {
        const x = -width/2 + i * cellWidth;
        const points = [
            new THREE.Vector3(x, -height/2, 0),
            new THREE.Vector3(x, height/2, 0)
        ];
        const geometry = new THREE.BufferGeometry().setFromPoints(points);
        const line = new THREE.Line(geometry, gridMaterial);
        gridGroup.add(line);
    }

    // Horizontal lines
    for (let j = 0; j <= poolGridSize; j++) {
        const y = -height/2 + j * cellHeight;
        const points = [
            new THREE.Vector3(-width/2, y, 0),
            new THREE.Vector3(width/2, y, 0)
        ];
        const geometry = new THREE.BufferGeometry().setFromPoints(points);
        const line = new THREE.Line(geometry, gridMaterial);
        gridGroup.add(line);
    }

    // Create cells for pseudo-color display
    const cellGeometry = new THREE.PlaneGeometry(cellWidth * 0.9, cellHeight * 0.9);
    const cellMaterial = new THREE.MeshBasicMaterial({
        color: 0x808080,
        transparent: true,
        opacity: 0.3,
        side: THREE.DoubleSide,
        depthWrite: false
    });

    const cells = [];
    for (let gridY = 0; gridY < poolGridSize; gridY++) {
        for (let gridX = 0; gridX < poolGridSize; gridX++) {
            const cell = new THREE.Mesh(cellGeometry, cellMaterial.clone());
            const x = -width/2 + gridX * cellWidth + cellWidth/2;
            const y = height/2 - gridY * cellHeight - cellHeight/2;
            cell.position.set(x, y, 0.01);
            gridGroup.add(cell);
            cells.push(cell);
        }
    }

    // Position and rotate grid
    gridGroup.position.set(positionX, positionY, positionZ);
    gridGroup.rotation.y = Math.PI / 2; // Face left

    scene.add(gridGroup);

    // Add label
    addTextLabel(label, positionX, positionY + 3, positionZ, 1);

    return { grid: gridGroup, cells: cells, size: poolGridSize };
}

// Update a pooling map cell with pseudo-color
function updatePoolingMapCell(gridX, gridY, value, cells, size = GRID_SIZE / 2) {
    const cellIndex = gridY * size + gridX;
    const cell = cells[cellIndex];
    if (!cell) return;

    let color, opacity;

    if (value > 0) {
        // Positive value: yellow to red gradient
        const intensity = Math.min(Math.abs(value) / 100, 1.0);
        color = new THREE.Color(0xff0000);
        color.lerp(new THREE.Color(0xffff00), 1 - intensity);
        opacity = 0.3 + intensity * 0.5;
    } else if (value < 0) {
        // Negative value: cyan to blue gradient
        const intensity = Math.min(Math.abs(value) / 100, 1.0);
        color = new THREE.Color(0x0000ff);
        color.lerp(new THREE.Color(0x00ffff), 1 - intensity);
        opacity = 0.3 + intensity * 0.5;
    } else {
        // Zero: transparent gray
        color = new THREE.Color(0x808080);
        opacity = 0.3;
    }

    cell.material.color.copy(color);
    cell.material.opacity = opacity;
    cell.material.side = THREE.DoubleSide; // Ensure double-sided
    cell.material.transparent = true; // Ensure transparency
    cell.material.depthWrite = false; // Fix transparency sorting
    cell.material.needsUpdate = true;
}

// Create visualization for pooling maps
function createPoolingMapsVisualization() {
    // Create a group for pooling maps
    const poolingGroup = new THREE.Group();
    const poolMapSize = GRID_SIZE / 2; // 14x14 after 2x2 pooling

    // Create several pooling maps (e.g., 4 maps)
    const mapSpacing = 3;
    const zSpacing = mapSpacing * 2; // Double Z-axis spacing for better separation
    edgeDetectionState.poolingMapData = []; // Store pooling map data

    for (let i = 0; i < 4; i++) {
        const mapX = 0 + (i % 2) * mapSpacing; // Position closer to cat
        const mapZ = (Math.floor(i / 2) - 0.5) * zSpacing + 5; // Move in Z direction

        // Create pooling map grid
        const poolGrid = createPoolingMapGrid(
            mapX,
            2, // Y position
            mapZ,
            `池化图 ${i+1}`
        );

        poolGrid.grid.position.y = 2; // Ensure Y position
        poolingGroup.add(poolGrid.grid);

        // Store pooling map data
        edgeDetectionState.poolingMapData.push({
            grid: poolGrid.grid,
            cells: poolGrid.cells,
            size: poolGrid.size,
            data: new Array(poolGrid.size * poolGrid.size).fill(0)
        });
    }

    scene.add(poolingGroup);
    animationObjects.poolingMaps = poolingGroup;
    edgeDetectionState.poolingMaps = poolingGroup;

    // Add overall label
    addTextLabel('池化特征图', 0, 8, 5, 1.5); // Move in Z direction

    // Create 2x2 pooling window for visualization
    createPoolingWindow();
}

// Create 2x2 pooling window for visualization
function createPoolingWindow() {
    const windowSize = 2;
    const poolGridSize = GRID_SIZE / 2; // 14
    const cellSize = 4 / poolGridSize; // Cell width in world units (pooling map width = 4)

    const windowGroup = new THREE.Group();

    // Create 2x2 grid cells
    for (let y = 0; y < windowSize; y++) {
        for (let x = 0; x < windowSize; x++) {
            const cellGeometry = new THREE.PlaneGeometry(cellSize * 0.9, cellSize * 0.9);
            const cellMaterial = new THREE.MeshBasicMaterial({
                color: 0xff4444, // Red color for pooling window
                transparent: true,
                opacity: 0.7,
                side: THREE.DoubleSide
            });

            const cell = new THREE.Mesh(cellGeometry, cellMaterial);
            const posX = (x - 0.5) * cellSize; // Center the 2x2 window
            const posY = (0.5 - y) * cellSize; // Invert Y for correct orientation

            cell.position.set(posX, posY, 0.02); // Slightly above pooling map
            cell.userData = { x, y }; // Store grid coordinates

            windowGroup.add(cell);
        }
    }

    // Add border
    const borderGeometry = new THREE.PlaneGeometry(cellSize * 2, cellSize * 2);
    const edges = new THREE.EdgesGeometry(borderGeometry);
    const border = new THREE.LineSegments(edges, new THREE.LineBasicMaterial({
        color: 0xff0000,
        linewidth: 2
    }));
    border.position.set(0, 0, 0.01);
    windowGroup.add(border);

    windowGroup.visible = false; // Hidden initially
    scene.add(windowGroup);
    animationObjects.poolingWindow = windowGroup;
}

// Move pooling window over a pooling map
function movePoolingWindow(poolMapIndex, gridX, gridY) {
    const windowGroup = animationObjects.poolingWindow;
    if (!windowGroup || !edgeDetectionState.poolingMapData) return;

    const poolMapData = edgeDetectionState.poolingMapData[poolMapIndex];
    if (!poolMapData || !poolMapData.grid) return;

    const poolGridSize = poolMapData.size;
    const cellSize = 4 / poolGridSize; // Pooling map width = 4

    // Calculate position relative to pooling map grid
    const poolMapPos = poolMapData.grid.position;
    const poolMapRot = poolMapData.grid.rotation;

    // Window center position relative to pooling map top-left corner
    // gridX, gridY are the top-left corner of the 2x2 window
    const zPos = -2 + gridX * cellSize + cellSize; // Center of 2x2 window in Z (width dimension)
    const yPos = 2.5 - gridY * cellSize - cellSize; // Center of 2x2 window in Y (height dimension)

    windowGroup.position.x = poolMapPos.x;
    windowGroup.position.y = poolMapPos.y + yPos;
    windowGroup.position.z = poolMapPos.z + zPos;
    windowGroup.rotation.copy(poolMapRot);
    windowGroup.visible = true;
}

// ============================================================================
// Second Convolution and Pooling Functions
// ============================================================================

// Start second convolution on the 4 pooling maps
function startSecondConvolution() {
    if (secondConvState.isActive) return;

    console.log('Starting second convolution on pooling maps');
    secondConvState.isActive = true;
    secondConvState.currentStep = 1;

    // Store references to input pooling maps
    secondConvState.inputPoolingMaps = edgeDetectionState.poolingMapData;

    // Reset animation state
    secondConvState.currentInputMap = 0;
    secondConvState.currentKernel = 0;
    secondConvState.convScanX = 0;
    secondConvState.convScanY = 0;
    secondConvState.convMaps = [];
    secondConvState.convMapData = [];
    secondConvState.secondPoolingCompleted = false;

    // Update UI
    updateStepDescription('开始第二次卷积：在池化图上应用3x3卷积核...');
    disableButtonsExcept('extract-features'); // Keep extract-features button disabled

    // Create convolution maps visualization (12 maps: 4 input × 3 kernels)
    createSecondConvMapsVisualization();

    // Start convolution animation
    setTimeout(() => {
        performSecondConvolutionStep();
    }, getAnimationDelay(1000));
}

// Create visualization for second convolution maps
function createSecondConvMapsVisualization() {
    // Each input pooling map (14x14) will produce 3 convolution maps (12x12)
    // Total: 12 convolution maps arranged in a grid
    const numInputMaps = 4;
    const numKernels = 3;
    const convMapSize = 12; // 14 - 3 + 1 = 12 (valid positions for 3x3 kernel on 14x14 input)

    // Create a group for all convolution maps
    const convMapsGroup = new THREE.Group();
    const mapSpacingX = 3.5;
    const mapSpacingZ = 4;
    const startX = 5; // Position between first pooling and neural network
    const startZ = -8;

    // Clear previous data
    secondConvState.convMaps = [];
    secondConvState.convMapData = [];

    for (let inputIdx = 0; inputIdx < numInputMaps; inputIdx++) {
        for (let kernelIdx = 0; kernelIdx < numKernels; kernelIdx++) {
            const mapIndex = inputIdx * numKernels + kernelIdx;
            const row = Math.floor(mapIndex / 4); // 3 rows of 4 maps
            const col = mapIndex % 4;

            const mapX = startX + col * mapSpacingX;
            const mapZ = startZ + row * mapSpacingZ;

            // Create convolution map grid (12x12)
            const convGrid = createSecondConvMapGrid(
                mapX,
                2, // Y position
                mapZ,
                `Conv2 ${inputIdx+1}-${kernelIdx+1}`,
                convMapSize
            );

            convGrid.grid.position.y = 2;
            convMapsGroup.add(convGrid.grid);

            // Store convolution map data
            secondConvState.convMaps.push(convGrid.grid);
            secondConvState.convMapData.push({
                grid: convGrid.grid,
                cells: convGrid.cells,
                size: convGrid.size,
                data: new Array(convGrid.size * convGrid.size).fill(0),
                inputMapIndex: inputIdx,
                kernelIndex: kernelIdx
            });
        }
    }

    scene.add(convMapsGroup);
    animationObjects.secondConvMaps = convMapsGroup;

    // Add overall label
    addTextLabel('第二次卷积特征图', 10, 8, 0, 1.5);
}

// Create a second convolution map grid with custom size (e.g., 12x12)
function createSecondConvMapGrid(positionX, positionY, positionZ, label, gridSize = 12) {
    const width = 4; // Same size as pooling maps
    const height = 5;

    // Create group for grid
    const gridGroup = new THREE.Group();

    // Create base plane (semi-transparent background)
    const planeGeometry = new THREE.PlaneGeometry(width, height);
    const planeMaterial = new THREE.MeshPhongMaterial({
        color: 0xf72585, // Pink color for second convolution maps
        transparent: true,
        opacity: 0.2,
        side: THREE.DoubleSide
    });
    const basePlane = new THREE.Mesh(planeGeometry, planeMaterial);
    basePlane.position.set(0, 0, 0);
    gridGroup.add(basePlane);

    // Create grid lines
    const gridMaterial = new THREE.LineBasicMaterial({
        color: 0xffffff,
        transparent: true,
        opacity: 0.3,
        side: THREE.DoubleSide
    });
    const cellWidth = width / gridSize;
    const cellHeight = height / gridSize;

    // Vertical lines
    for (let i = 0; i <= gridSize; i++) {
        const x = -width/2 + i * cellWidth;
        const points = [
            new THREE.Vector3(x, -height/2, 0),
            new THREE.Vector3(x, height/2, 0)
        ];
        const geometry = new THREE.BufferGeometry().setFromPoints(points);
        const line = new THREE.Line(geometry, gridMaterial);
        gridGroup.add(line);
    }

    // Horizontal lines
    for (let j = 0; j <= gridSize; j++) {
        const y = -height/2 + j * cellHeight;
        const points = [
            new THREE.Vector3(-width/2, y, 0),
            new THREE.Vector3(width/2, y, 0)
        ];
        const geometry = new THREE.BufferGeometry().setFromPoints(points);
        const line = new THREE.Line(geometry, gridMaterial);
        gridGroup.add(line);
    }

    // Create cells for pseudo-color display
    const cells = [];
    const cellGeometry = new THREE.PlaneGeometry(cellWidth * 0.9, cellHeight * 0.9);
    const cellMaterial = new THREE.MeshBasicMaterial({
        color: 0x808080,
        transparent: true,
        opacity: 0.3,
        side: THREE.DoubleSide,
        depthWrite: false
    });

    for (let gridY = 0; gridY < gridSize; gridY++) {
        for (let gridX = 0; gridX < gridSize; gridX++) {
            const cell = new THREE.Mesh(cellGeometry, cellMaterial.clone());
            const x = -width/2 + gridX * cellWidth + cellWidth/2;
            const y = height/2 - gridY * cellHeight - cellHeight/2;
            cell.position.set(x, y, 0.01);
            gridGroup.add(cell);
            cells.push(cell);
        }
    }

    // Position grid (rotate to face left)
    gridGroup.position.set(positionX, positionY, positionZ);
    gridGroup.rotation.y = Math.PI / 2; // Face left (negative X direction)

    // Add label
    addTextLabel(label, positionX, positionY + 3, positionZ, 1);

    return { grid: gridGroup, cells: cells, size: gridSize };
}

// Perform one step of second convolution
function performSecondConvolutionStep() {
    if (!secondConvState.isActive || secondConvState.currentStep !== 1) return;

    const numInputMaps = 4;
    const numKernels = 3;
    const inputSize = 14; // Pooling map size
    const outputSize = 12; // Convolution output size (14 - 3 + 1)

    const { currentInputMap, currentKernel, convScanX, convScanY } = secondConvState;

    // Check if all convolution is complete
    if (currentInputMap >= numInputMaps) {
        // All convolution completed
        secondConvState.currentStep = 2;
        updateStepDescription('第二次卷积完成，开始第二次池化...');

        // Move convolution maps (optional animation)
        // Start second pooling
        setTimeout(() => {
            startSecondPooling();
        }, getAnimationDelay(1000));
        return;
    }

    // Get current convolution map data
    const mapIndex = currentInputMap * numKernels + currentKernel;
    const convMapData = secondConvState.convMapData[mapIndex];
    if (!convMapData) return;

    // Simulate convolution response (in real CNN, this would be dot product of kernel and input patch)
    const response = computeSecondConvValue(currentInputMap, currentKernel, convScanX, convScanY);

    // Update convolution map cell
    const cellIndex = convScanY * outputSize + convScanX;
    if (cellIndex < convMapData.data.length) {
        convMapData.data[cellIndex] = response;
        updateSecondConvMapCell(convScanX, convScanY, response, convMapData.cells, outputSize);
    }

    // Move to next position
    secondConvState.convScanX++;
    if (secondConvState.convScanX >= outputSize) {
        secondConvState.convScanX = 0;
        secondConvState.convScanY++;
        if (secondConvState.convScanY >= outputSize) {
            // Current convolution map completed
            secondConvState.convScanY = 0;
            secondConvState.currentKernel++;
            if (secondConvState.currentKernel >= numKernels) {
                secondConvState.currentKernel = 0;
                secondConvState.currentInputMap++;
                updateStepDescription(`完成输入图 ${currentInputMap+1}/4，继续下一个...`);
            }
        }
    }

    // Schedule next step
    setTimeout(() => {
        performSecondConvolutionStep();
    }, getAnimationDelay(50));
}

// Compute simulated convolution value for second convolution
function computeSecondConvValue(inputMapIndex, kernelIndex, gridX, gridY) {
    // Generate interesting patterns based on input map and kernel
    // This is just for visualization - in real CNN this would be actual convolution

    // Base value from input pooling map data (if available)
    let baseValue = 0;
    if (edgeDetectionState.poolingMapData && edgeDetectionState.poolingMapData[inputMapIndex]) {
        const poolData = edgeDetectionState.poolingMapData[inputMapIndex].data;
        // Use corresponding position in pooling map (scaled from 14x14 to 12x12)
        const poolX = Math.floor(gridX * 14/12);
        const poolY = Math.floor(gridY * 14/12);
        const poolIndex = poolY * 14 + poolX;
        if (poolIndex < poolData.length) {
            baseValue = poolData[poolIndex] || 0;
        }
    }

    // Apply different kernel patterns
    switch (kernelIndex) {
        case 0: // Edge detector
            return Math.sin(gridX * 0.3) * 40 + baseValue * 0.5;
        case 1: // Blob detector
            const dx = gridX - 6;
            const dy = gridY - 6;
            return Math.exp(-(dx*dx + dy*dy) / 20) * 60 + baseValue * 0.3;
        case 2: // Texture detector
            return Math.sin(gridX * 0.5) * Math.cos(gridY * 0.5) * 50 + baseValue * 0.4;
        default:
            return Math.sin((gridX + gridY) * 0.2) * 30 + baseValue * 0.5;
    }
}

// Update a second convolution map cell with pseudo-color
function updateSecondConvMapCell(gridX, gridY, value, cells, size = 12) {
    const cellIndex = gridY * size + gridX;
    const cell = cells[cellIndex];
    if (!cell) return;

    let color, opacity;

    if (value > 0) {
        // Positive value: pink to purple gradient
        const intensity = Math.min(Math.abs(value) / 100, 1.0);
        color = new THREE.Color(0xff00ff); // Pink
        color.lerp(new THREE.Color(0x800080), 1 - intensity); // Purple
        opacity = 0.3 + intensity * 0.5;
    } else if (value < 0) {
        // Negative value: cyan to blue gradient
        const intensity = Math.min(Math.abs(value) / 100, 1.0);
        color = new THREE.Color(0x00ffff); // Cyan
        color.lerp(new THREE.Color(0x0000ff), 1 - intensity); // Blue
        opacity = 0.3 + intensity * 0.5;
    } else {
        // Zero value: gray
        color = new THREE.Color(0x808080);
        opacity = 0.2;
    }

    cell.material.color.copy(color);
    cell.material.opacity = opacity;
    cell.material.side = THREE.DoubleSide;
    cell.material.transparent = true;
    cell.material.depthWrite = false;
    cell.material.needsUpdate = true;
}

// Start second pooling on convolution maps
function startSecondPooling() {
    secondConvState.currentStep = 2;
    secondConvState.poolScanX = 0;
    secondConvState.poolScanY = 0;
    secondConvState.poolingMaps = [];
    secondConvState.secondPoolingMapData = [];

    updateStepDescription('开始第二次池化：在卷积特征图上应用2x2最大池化...');

    // Create second pooling maps visualization (12 maps, 6x6 size after 2x2 pooling of 12x12)
    createSecondPoolingMapsVisualization();

    // Start pooling animation
    setTimeout(() => {
        performSecondPoolingStep();
    }, getAnimationDelay(1000));
}

// Create visualization for second pooling maps
function createSecondPoolingMapsVisualization() {
    const numMaps = 12; // Same as convolution maps
    const poolMapSize = 6; // 12/2 = 6 after 2x2 pooling

    // Create a group for all pooling maps
    const poolingGroup = new THREE.Group();
    const mapSpacingX = 2.5;
    const mapSpacingZ = 2.5;
    const startX = 16; // Position between second convolution and neural network
    const startZ = -2;

    for (let i = 0; i < numMaps; i++) {
        const row = Math.floor(i / 6); // 2 rows of 6 maps
        const col = i % 6;

        const mapX = startX + col * mapSpacingX;
        const mapZ = startZ + row * mapSpacingZ;

        // Create pooling map grid (6x6)
        const poolGrid = createSecondPoolingMapGrid(
            mapX,
            2,
            mapZ,
            `Pool2 ${i+1}`,
            poolMapSize
        );

        poolGrid.grid.position.y = 2;
        poolingGroup.add(poolGrid.grid);

        // Store pooling map data
        secondConvState.poolingMaps.push(poolGrid.grid);
        secondConvState.secondPoolingMapData.push({
            grid: poolGrid.grid,
            cells: poolGrid.cells,
            size: poolGrid.size,
            data: new Array(poolGrid.size * poolGrid.size).fill(0),
            convMapIndex: i
        });
    }

    scene.add(poolingGroup);
    animationObjects.secondPoolingMaps = poolingGroup;

    // Add overall label
    addTextLabel('第二次池化特征图', 22, 8, 0, 1.5);
}

// Create a second pooling map grid with custom size (e.g., 6x6)
function createSecondPoolingMapGrid(positionX, positionY, positionZ, label, gridSize = 6) {
    const width = 3; // Smaller than convolution maps
    const height = 4;

    // Create group for grid
    const gridGroup = new THREE.Group();

    // Create base plane (semi-transparent background)
    const planeGeometry = new THREE.PlaneGeometry(width, height);
    const planeMaterial = new THREE.MeshPhongMaterial({
        color: 0x38b000, // Green color for second pooling maps
        transparent: true,
        opacity: 0.2,
        side: THREE.DoubleSide
    });
    const basePlane = new THREE.Mesh(planeGeometry, planeMaterial);
    basePlane.position.set(0, 0, 0);
    gridGroup.add(basePlane);

    // Create grid lines
    const gridMaterial = new THREE.LineBasicMaterial({
        color: 0xffffff,
        transparent: true,
        opacity: 0.3,
        side: THREE.DoubleSide
    });
    const cellWidth = width / gridSize;
    const cellHeight = height / gridSize;

    // Vertical lines
    for (let i = 0; i <= gridSize; i++) {
        const x = -width/2 + i * cellWidth;
        const points = [
            new THREE.Vector3(x, -height/2, 0),
            new THREE.Vector3(x, height/2, 0)
        ];
        const geometry = new THREE.BufferGeometry().setFromPoints(points);
        const line = new THREE.Line(geometry, gridMaterial);
        gridGroup.add(line);
    }

    // Horizontal lines
    for (let j = 0; j <= gridSize; j++) {
        const y = -height/2 + j * cellHeight;
        const points = [
            new THREE.Vector3(-width/2, y, 0),
            new THREE.Vector3(width/2, y, 0)
        ];
        const geometry = new THREE.BufferGeometry().setFromPoints(points);
        const line = new THREE.Line(geometry, gridMaterial);
        gridGroup.add(line);
    }

    // Create cells for pseudo-color display
    const cells = [];
    const cellGeometry = new THREE.PlaneGeometry(cellWidth * 0.9, cellHeight * 0.9);
    const cellMaterial = new THREE.MeshBasicMaterial({
        color: 0x808080,
        transparent: true,
        opacity: 0.3,
        side: THREE.DoubleSide,
        depthWrite: false
    });

    for (let gridY = 0; gridY < gridSize; gridY++) {
        for (let gridX = 0; gridX < gridSize; gridX++) {
            const cell = new THREE.Mesh(cellGeometry, cellMaterial.clone());
            const x = -width/2 + gridX * cellWidth + cellWidth/2;
            const y = height/2 - gridY * cellHeight - cellHeight/2;
            cell.position.set(x, y, 0.01);
            gridGroup.add(cell);
            cells.push(cell);
        }
    }

    // Position grid (rotate to face left)
    gridGroup.position.set(positionX, positionY, positionZ);
    gridGroup.rotation.y = Math.PI / 2; // Face left (negative X direction)

    // Add label
    addTextLabel(label, positionX, positionY + 2.5, positionZ, 0.8);

    return { grid: gridGroup, cells: cells, size: gridSize };
}

// Perform one step of second pooling
function performSecondPoolingStep() {
    if (!secondConvState.isActive || secondConvState.currentStep !== 2) return;

    const numMaps = 12;
    const poolMapSize = 6; // 12/2 = 6

    const { poolScanX, poolScanY } = secondConvState;

    // Check if all pooling is complete
    if (poolScanY >= poolMapSize) {
        // All pooling completed
        secondConvState.secondPoolingCompleted = true;
        secondConvState.isActive = false;
        // Also mark edge detection as inactive since the full pipeline is complete
        edgeDetectionState.isActive = false;

        updateStepDescription('第二次卷积和池化完成！正在移动特征图到神经网络输入层...');

        // Move feature maps to input neuron positions
        moveFeatureMapsToInputNeurons();

        // Enable buttons
        currentStep = 0;
        enableAllButtons();
        return;
    }

    // Update all pooling maps at current position
    for (let mapIdx = 0; mapIdx < numMaps; mapIdx++) {
        const poolMapData = secondConvState.secondPoolingMapData[mapIdx];
        if (!poolMapData) continue;

        // Simulate pooling value (max of 2x2 region in corresponding convolution map)
        const value = computeSecondPoolingValue(mapIdx, poolScanX, poolScanY);

        // Update pooling map cell
        const cellIndex = poolScanY * poolMapSize + poolScanX;
        if (cellIndex < poolMapData.data.length) {
            poolMapData.data[cellIndex] = value;
            updateSecondPoolingMapCell(poolScanX, poolScanY, value, poolMapData.cells, poolMapSize);
        }
    }

    // Move to next position
    secondConvState.poolScanX++;
    if (secondConvState.poolScanX >= poolMapSize) {
        secondConvState.poolScanX = 0;
        secondConvState.poolScanY++;
    }

    // Schedule next step
    setTimeout(() => {
        performSecondPoolingStep();
    }, getAnimationDelay(80));
}

// Compute simulated pooling value for second pooling
function computeSecondPoolingValue(mapIndex, gridX, gridY) {
    // Max of 2x2 region in corresponding convolution map
    // For visualization, use pattern based on map index
    const baseValue = Math.sin((gridX + gridY) * 0.5 + mapIndex * 0.3) * 40;

    // Add some variation
    switch (mapIndex % 3) {
        case 0: return baseValue + 20;
        case 1: return baseValue - 20;
        case 2: return baseValue * 1.2;
        default: return baseValue;
    }
}

// Update a second pooling map cell with pseudo-color
function updateSecondPoolingMapCell(gridX, gridY, value, cells, size = 6) {
    const cellIndex = gridY * size + gridX;
    const cell = cells[cellIndex];
    if (!cell) return;

    let color, opacity;

    if (value > 0) {
        // Positive value: yellow to orange gradient
        const intensity = Math.min(Math.abs(value) / 100, 1.0);
        color = new THREE.Color(0xffff00); // Yellow
        color.lerp(new THREE.Color(0xff8800), 1 - intensity); // Orange
        opacity = 0.4 + intensity * 0.4;
    } else if (value < 0) {
        // Negative value: light blue to dark blue gradient
        const intensity = Math.min(Math.abs(value) / 100, 1.0);
        color = new THREE.Color(0x88ffff); // Light blue
        color.lerp(new THREE.Color(0x0088ff), 1 - intensity); // Dark blue
        opacity = 0.4 + intensity * 0.4;
    } else {
        // Zero value: gray
        color = new THREE.Color(0x808080);
        opacity = 0.3;
    }

    cell.material.color.copy(color);
    cell.material.opacity = opacity;
    cell.material.side = THREE.DoubleSide;
    cell.material.transparent = true;
    cell.material.depthWrite = false;
    cell.material.needsUpdate = true;
}

// Move second pooling feature maps to input neuron positions
function moveFeatureMapsToInputNeurons() {
    // Check if neural network and feature maps exist
    if (!animationObjects.neuralNetwork || !secondConvState.secondPoolingMapData) {
        console.warn('Neural network or feature maps not available');
        return;
    }

    const inputNeurons = animationObjects.neuralNetwork.inputNeurons;
    const featureMaps = secondConvState.secondPoolingMapData;

    // Make sure we have 12 of each
    if (inputNeurons.length !== 12 || featureMaps.length !== 12) {
        console.warn(`Mismatch: ${inputNeurons.length} neurons, ${featureMaps.length} feature maps`);
        return;
    }

    updateStepDescription(`移动12张特征图到12个输入神经元位置...`);

    // Move each feature map to corresponding input neuron position
    featureMaps.forEach((featureMap, index) => {
        if (!featureMap.grid || !inputNeurons[index]) return;

        const neuron = inputNeurons[index];
        const neuronPos = neuron.position;

        // Calculate target position: slightly to the left of the neuron
        // Since neurons are at X=29, place feature maps at X=27 (2 units left)
        const targetX = neuronPos.x - 2; // 29 - 2 = 27
        const targetY = neuronPos.y; // Same Y position
        const targetZ = neuronPos.z; // Same Z position

        // Also rotate feature maps to face the neuron (currently facing left)
        // They should face right towards the neuron
        const targetRotation = new THREE.Euler(0, -Math.PI/2, 0); // Face right

        // Create animation
        new TWEEN.Tween(featureMap.grid.position)
            .to({ x: targetX, y: targetY, z: targetZ }, 1500)
            .easing(TWEEN.Easing.Quadratic.Out)
            .delay(index * 100) // Stagger animations
            .start();

        // Animate rotation
        new TWEEN.Tween(featureMap.grid.rotation)
            .to({ x: targetRotation.x, y: targetRotation.y, z: targetRotation.z }, 1500)
            .easing(TWEEN.Easing.Quadratic.Out)
            .delay(index * 100)
            .start();

        // Optional: scale down feature maps to fit near neurons
        // Feature maps are currently 3x4 units, scale down to 1.5x2
        new TWEEN.Tween(featureMap.grid.scale)
            .to({ x: 0.5, y: 0.5, z: 0.5 }, 1200)
            .easing(TWEEN.Easing.Quadratic.Out)
            .delay(index * 100)
            .start();
    });

    // After all animations complete, update description
    setTimeout(() => {
        updateStepDescription('特征图已移动到输入神经元位置，可以点击"处理特征"继续。');
    }, 2000 + 12 * 100);
}

// ============================================================================

// Initialize the application when DOM is loaded
document.addEventListener('DOMContentLoaded', init);
