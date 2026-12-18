//引入Express 和 HTTP 模块
const express = require('express');
const http = require('http');
const path = require('path');
const net = require('net');
//创建 Express 应用
const app = express();
//添加文件模块
const fs = require('fs');

const SERVER_HOST = 'localhost';
const SERVER_PORT = 8888;
const dataGenerators = require('./data-generators');

const server = http.createServer(app);
// 引入Socket依赖并创建SocketIO对象
const socketIo = require('socket.io');
const io = socketIo(server);
// 设备类型常量
const DEVICE_TYPES = {
    TOWER_CRANE_WORK: '塔吊作业（单次发送）',
    TOWER_DATA: '塔吊实时数据（周期发送）',
    ELEVATOR_WORK: '升降机作业（单次发送）',
    ELEVATOR_REAL_TIME: '升降机实时数据（周期发送）',
    HIGH_FORMWORK: '高支模（单次发送）',
    DEEP_FOUNDATION: '深基坑（单次发送）',
    ENVIRONMENT_MONITORING: '环境监测',
    SPRINKLER_DEVICE: '喷淋设备'
};
// 设备状态管理
const deviceStatus = new Map([
    [1, { type: DEVICE_TYPES.TOWER_CRANE_WORK, group: 'tower_crane', running: false }],
    [2, { type: DEVICE_TYPES.TOWER_DATA, group: 'tower_crane', running: false }],
    [3, { type: DEVICE_TYPES.ELEVATOR_WORK, group: 'elevator', running: false }],
    [4, { type: DEVICE_TYPES.ELEVATOR_REAL_TIME, group: 'elevator', running: false }],
    [5, { type: DEVICE_TYPES.HIGH_FORMWORK, group: 'high_formwork', running: false }],
    [6, { type: DEVICE_TYPES.DEEP_FOUNDATION, group: 'deep_foundation', running: false }],
    [7, { type: DEVICE_TYPES.ENVIRONMENT_MONITORING, group: 'environment', running: false }],
    [8, { type: DEVICE_TYPES.SPRINKLER_DEVICE, group: 'sprinkler', running: false }]
]);

// 课程设计演示：默认启动全部设备自动模拟；设置 AUTO_DEMO=0 可恢复手工模式
const AUTO_DEMO = process.env.AUTO_DEMO !== '0';
const AUTO_DEVICES = {
    tower_crane: [
        { id: 1, interval: 30000 }, // 塔吊作业
        { id: 2, interval: 3000 }   // 塔吊实时
    ],
    elevator: [
        { id: 3, interval: 30000 }, // 升降机作业
        { id: 4, interval: 3000 }   // 升降机实时
    ],
    high_formwork: [{ id: 5, interval: 8000 }],
    deep_foundation: [{ id: 6, interval: 8000 }],
    environment: [{ id: 7, interval: 5000 }]
    // 喷淋由平台手动/定时模拟控制，不自动随机上报，避免覆盖平台控制状态
};
const autoSuppressedDevices = new Set();
const manualDisconnectedGroups = new Set();
const autoConnectingGroups = new Set();
//配置静态文件目录
app.use(express.static(path.join(__dirname, 'public')));
app.use(express.json());

// 配置文件路径
const CONFIG_FILE = path.join(__dirname, 'device-config.json');
// 连接分组管理
class ConnectionGroup {
    // 构造函数，定义组名，TCP连接对象，是否连接，定时器ID
    constructor(groupName) {
        this.groupName = groupName;
        this.socket = null;
        this.isConnected = false;
        this.intervalIds = new Map();
    }
    //发起一个TCP连接，使用Promise处理连接结果
    connect(host, port, callback) {
        return new Promise((resolve, reject) => {
            try {
                //创建TCP连接对象，并进行连接
                const client = new net.Socket();
                client.connect(port, host, () => {
                    this.socket = client;
                    this.isConnected = true;
                    console.log(`连接成功 (组: ${this.groupName})`);
                    if (callback) callback(true);
                    resolve(true);
                });
                client.on('data', (data) => {
                    console.log(`收到服务器响应 (组: ${this.groupName}): ${data.toString()}`);
                    io.emit('server_response', {
                        group: this.groupName,
                        message: data.toString()
                    });
                });
                //处理TCP连接错误，打印错误信息
                client.on('error', (err) => {
                    console.error(`连接错误 (组: ${this.groupName}):`, err.message);
                    if (callback) callback(false);
                    reject(err);
                });
                client.on('close', () => {
                    console.log(`连接关闭 (组: ${this.groupName})`);
                    this.isConnected = false;
                    this.socket = null;
                    this.intervalIds.forEach((intervalId, deviceId) => {
                        clearInterval(intervalId);
                    });
                    this.intervalIds.clear();
                    
                    io.emit('connection_status', {
                        group: this.groupName,
                        connected: false
                    });
                });

            } catch (error) {
                console.error(`连接异常 (组: ${this.groupName}):`, error.message);
                if (callback) callback(false);
                reject(error);
            }
        });
    }
    // 发送数据
    sendData(data) {
        if (!this.isConnected || !this.socket) {
            console.error(`连接未建立，无法发送数据 (组: ${this.groupName})`);
            return false;
        }

        try {
            //将数据转为buffer，然后写入缓冲区，通过TCP连接发送
            const jsonString = typeof data === 'string' ? data : JSON.stringify(data);
            const dataBytes = Buffer.from(jsonString, 'utf8');
            const lengthBuffer = Buffer.alloc(4);
            lengthBuffer.writeInt32BE(dataBytes.length, 0);
            
            const buffer = Buffer.concat([lengthBuffer, dataBytes]);
            this.socket.write(buffer);
            
            console.log(`发送数据 (组: ${this.groupName}): ${jsonString}`);
            return true;
        } catch (error) {
            console.error(`发送数据失败 (组: ${this.groupName}):`, error.message);
            return false;
        }
    }
    startPeriodicSending(deviceId, dataGenerator, interval = 3000) {
        if (this.intervalIds.has(deviceId)) {
            console.warn(`设备 ${deviceId} 已在周期发送中`);
            return;
        }

        const intervalId = setInterval(() => {
            try {
                const data = dataGenerator();
                this.sendData(data);
                
                io.emit('data_sent', {
                    deviceId: deviceId,
                    data: data,
                    timestamp: new Date().toISOString()
                });
            } catch (error) {
                console.error(`周期发送数据失败 (设备: ${deviceId}):`, error.message);
                this.stopPeriodicSending(deviceId);
            }
        }, interval);

        this.intervalIds.set(deviceId, intervalId);
        console.log(`开始周期发送数据 (设备: ${deviceId}, 组: ${this.groupName})`);
    }
    // 停止发送数据
    stopPeriodicSending(deviceId) {
        if (this.intervalIds.has(deviceId)) {
            clearInterval(this.intervalIds.get(deviceId));
            this.intervalIds.delete(deviceId);
            console.log(`停止周期发送数据 (设备: ${deviceId}, 组: ${this.groupName})`);
        }
    }
    // 断开连接
    disconnect() {
        if (this.socket) {
            this.socket.destroy();
        }
        this.isConnected = false;
        this.socket = null;
        
        this.intervalIds.forEach((intervalId, deviceId) => {
            clearInterval(intervalId);
        });
        this.intervalIds.clear();
    }
}
// 全局连接组管理
const connectionGroups = new Map();

// 初始化连接组
function initializeConnectionGroups() {
    const groups = ['tower_crane', 'elevator', 'high_formwork', 'deep_foundation', 'environment', 'sprinkler'];
    groups.forEach(group => {
        connectionGroups.set(group, new ConnectionGroup(group));
    });
}
initializeConnectionGroups()
// 读取设备配置
function readDeviceConfig() {
    try {
        if (fs.existsSync(CONFIG_FILE)) {
            const data = fs.readFileSync(CONFIG_FILE, 'utf8');
            return JSON.parse(data);
        }
    } catch (error) {
        console.error('读取设备配置失败:', error.message);
    }
    // 返回默认配置
    return {
        towerCraneWork: {
            code: "TowerCrane",
            id: "TC1001",
            liftingPointHeight: { min: 8, max: 12 },
            liftingPointHeightUnload: { min: 20, max: 30 },
            liftingPointRadius: { min: 15, max: 20 },
            liftingPointRadiusUnload: { min: 20, max: 25 },
            startAngle: { min: 300, max: 360 },
            endAngle: { min: 0, max: 50 },
            maxPercent: { min: 30, max: 50 },
            maxWindSpeed: { min: 2, max: 5 },
            weight: { min: 10, max: 20 },
            minRadius: { min: 15, max: 20 },
            maxRadius: { min: 20, max: 25 },
            minHeight: { min: 8, max: 12 },
            maxHeight: { min: 20, max: 30 },

        },
        towerCraneRealTime: {
            code: "TowerCrane",
            id: "TC1001",
            rotation: { min: 0, max: 360 },
            height: { min: 70, max: 80 },
            amplitude: { min: 20, max: 25 },
            weight: { min: 10, max: 20 },
            moment: { min: 300, max: 400 },
            windSpeed: { min: 1, max: 4 },
            obliquity: { min: 0, max: 1 },

        },
        elevatorWork: {
            code: "ee1",
            id: 2001,
            angleY: { min: -1, max: 1 },
            endFloor: { min: 20, max: 30 },
            weight: { min: 80, max: 100 },
            speed: { min: 1, max: 3 },
            startHeight: { min: 25, max: 35 },
            endHeight: { min: 70, max: 80 },
            angle: { min: -1, max: 1 },
            startFloor: { min: 15, max: 25 },
            numberOfPeople: { min: 5, max: 15 },
            wind: { min: 2, max: 5 },
            height: { min: 40, max: 50 }
        },
        elevatorRealTime: {
            code: "ee1",
            id: 2001,
            weightPercent: { min: 20, max: 40 },
            weight: { min: 1, max: 2 },
            speed: { min: 1, max: 2 },
            startHeight: { min: 5, max: 15 },
            endHeight: { min: 20, max: 30 },
            avgSpeed: { min: 1.5, max: 2.5 },
            xAngle: { min: -0.5, max: 0.5 },
            yAngle: { min: -0.2, max: 0.2 },
            numberOfPeople: { min: 5, max: 12 },
            height: { min: 50, max: 65 },
            wind: { min: 3, max: 6 }
        },
        highFormwork: {
            code: "hfm1",
            id: 3001,
            xAngle: { min: -0.1, max: 0.1 },
            pressure: { min: 4, max: 7 },
            yAngle: { min: -0.05, max: 0.05 },
            batteryLevel: { min: 70, max: 90 },
            settlement: { min: 0.5, max: 1 }
        },
        deepFoundation: {
            code: "dfp1",
            id: 4001,
            strain: { min: 150, max: 200 },
            settlementRate: { min: 1, max: 3 },
            settlement: { min: 8, max: 12 },
            horizontalDisplacement: { min: 20, max: 25 },
            xAngle: { min: 0.1, max: 0.2 },
            earthPressure: { min: 45, max: 55 },
            yAngle: { min: 0.05, max: 0.15 },
            waterLevel: { min: -3, max: 0 }
        },
        environment: {
            code: "env1",
            id: 10,
            temp: { min: 5, max: 15 },
            pm10: { min: 3, max: 8 },
            pm25: { min: 10, max: 25 },
            airPres: { min: 990, max: 1010 },
            tsp: { min: 300, max: 400 },
            noise: { min: 60, max: 75 },
            humi: { min: 20, max: 35 },
            windSpeed: { min: 0.2, max: 0.8 }
        },
        sprinkler: {
            code: "pl1001",
            id: "pl1001",
            status: { min: 0, max: 1 }
        }
    };
}
// 保存设备配置
function saveDeviceConfig(config) {
    try {
        fs.writeFileSync(CONFIG_FILE, JSON.stringify(config, null, 2), 'utf8');
        console.log('设备配置已保存');
        return true;
    } catch (error) {
        console.error('保存设备配置失败:', error.message);
        return false;
    }
}
// 获取数据生成器
function getDataGenerator(deviceId) {
    const config = readDeviceConfig();
    switch (deviceId) {
        case 1: return () => dataGenerators.generateTowerCraneWorkData(config.towerCraneWork);
        case 2: return () => dataGenerators.generateTowerCraneRealTimeData(config.towerCraneRealTime);
        case 3: return () => dataGenerators.generateElevatorWorkData(config.elevatorWork);
        case 4: return () => dataGenerators.generateElevatorData(config.elevatorRealTime);
        case 5: return () => dataGenerators.generateHighFormworkData(config.highFormwork);
        case 6: return () => dataGenerators.generateDeepFoundationPitData(config.deepFoundation);
        case 7: return () => dataGenerators.generateEnvironmentMonitoringData(config.environment);
        case 8: return () => dataGenerators.generateSprinklerData(config.sprinkler);
        default: return () => ({ error: '未知设备' });
    }
}

// ============================ 课程演示自动模式 ============================

async function ensureAutoGroupConnected(groupName) {
    if (manualDisconnectedGroups.has(groupName)) return false;
    const group = connectionGroups.get(groupName);
    if (!group) return false;
    if (group.isConnected) return true;
    if (autoConnectingGroups.has(groupName)) return false;

    autoConnectingGroups.add(groupName);
    try {
        await group.connect(SERVER_HOST, SERVER_PORT);
        io.emit('connection_status', { group: groupName, connected: group.isConnected });
        return group.isConnected;
    } catch (error) {
        console.warn(`自动模拟连接失败 (${groupName})，稍后重试: ${error.message}`);
        return false;
    } finally {
        autoConnectingGroups.delete(groupName);
    }
}

function startAutoDevice(groupName, deviceId, interval) {
    if (autoSuppressedDevices.has(deviceId)) return;
    const group = connectionGroups.get(groupName);
    const status = deviceStatus.get(deviceId);
    if (!group || !group.isConnected || !status) return;

    const generator = getDataGenerator(deviceId);
    try {
        if (!group.intervalIds.has(deviceId)) {
            // 首次启动立即发一条，避免页面打开后等待第一个周期
            group.sendData(generator());
            group.startPeriodicSending(deviceId, generator, interval);
        }
        status.running = true;
        io.emit('device_status_changed', { deviceId, running: true });
    } catch (error) {
        console.warn(`自动模拟设备 ${deviceId} 发送失败: ${error.message}`);
    }
}

async function runAutoDemo() {
    if (!AUTO_DEMO) return;
    for (const [groupName, devices] of Object.entries(AUTO_DEVICES)) {
        if (manualDisconnectedGroups.has(groupName)) continue;
        const connected = await ensureAutoGroupConnected(groupName);
        if (!connected) continue;
        for (const item of devices) {
            startAutoDevice(groupName, item.id, item.interval);
        }
    }
}

// Socket.io连接处理
io.on('connection', (socket) => {
    console.log('客户端连接');

    // 发送初始状态
    const status = {};
    connectionGroups.forEach((group, groupName) => {
        status[groupName] = group.isConnected;
    });
    setTimeout(() => {
        socket.emit('initial_status', { 
            connectionStatus: status,
            deviceStatus: Object.fromEntries(deviceStatus)
        });
    }, 1000);

    // 切换设备状态
    socket.on('toggle_device', async (data) => {
        const { deviceId } = data;
        const status = deviceStatus.get(deviceId);
        
        if (!status) {
            socket.emit('error', { message: `设备 ${deviceId} 不存在` });
            return;
        }

        const group = connectionGroups.get(status.group);
        // 用户手动操作设备时，解除自动模式的暂停标记
        autoSuppressedDevices.delete(deviceId);
        manualDisconnectedGroups.delete(status.group);
        
        try {
            if (deviceId === 8) {
                // 喷淋设备特殊处理
                if (!group.isConnected) {
                    await group.connect(SERVER_HOST, SERVER_PORT, (success) => {
                        if (success) {
                            const generator = getDataGenerator(deviceId);
                            const data = generator();
                            group.sendData(data);
                            status.running = true;
                            socket.emit('device_status_changed', { deviceId, running: true });
                            socket.emit('connection_status', { group: status.group, connected: true });
                        }
                    });
                } else {
                    group.disconnect();
                    status.running = false;
                    autoSuppressedDevices.add(deviceId);
                    manualDisconnectedGroups.add(status.group);
                    socket.emit('device_status_changed', { deviceId, running: false });
                    socket.emit('connection_status', { group: status.group, connected: false });
                }
            } else {
                if (!status.running) {
                    // 启动设备
                    if (!group.isConnected) {
                        const connected = await group.connect(SERVER_HOST, SERVER_PORT);
                        if (!connected) {
                            socket.emit('error', { message: '连接服务器失败' });
                            return;
                        }
                        socket.emit('connection_status', { group: status.group, connected: true });
                    }

                    if (deviceId === 2 || deviceId === 4) {
                        // 周期发送设备
                        const generator = getDataGenerator(deviceId);
                        group.startPeriodicSending(deviceId, generator);
                    } else {
                        // 单次发送设备
                        const generator = getDataGenerator(deviceId);
                        const data = generator();
                        group.sendData(data);
                        socket.emit('data_sent', {
                            deviceId: deviceId,
                            data: data,
                            timestamp: new Date().toISOString()
                        });
                        
                        // 单次发送设备发送完成后保持运行状态，以便复用TCP连接
                        // 不再将status.running设置为false，保持连接状态
                    }
                    
                    status.running = true;
                    socket.emit('device_status_changed', { deviceId, running: true });
                } else {
                    // 停止设备（仅对周期发送设备有效）
                    if (deviceId === 2 || deviceId === 4) {
                        group.stopPeriodicSending(deviceId);
                        status.running = false;
                        autoSuppressedDevices.add(deviceId);
                        socket.emit('device_status_changed', { deviceId, running: false });
                        
                        // 停止设备2或4时，不再断开TCP连接，保持连接以便后续使用
                        // group.disconnect();
                        // socket.emit('connection_status', { group: status.group, connected: false });
                    }
                    // 自动模式下单次类设备也使用周期发送，手动点击一次即停止
                    else if (group.intervalIds.has(deviceId)) {
                        group.stopPeriodicSending(deviceId);
                        status.running = false;
                        autoSuppressedDevices.add(deviceId);
                        socket.emit('device_status_changed', { deviceId, running: false });
                    }
                    // 对于单次发送设备，再次点击按钮时继续发送数据
                    else {
                        // 服务端重启后 TCP 连接可能已断开，需要先重连再发送
                        if (!group.isConnected) {
                            const connected = await group.connect(SERVER_HOST, SERVER_PORT);
                            if (!connected) {
                                socket.emit('error', { message: '连接服务器失败' });
                                return;
                            }
                            socket.emit('connection_status', { group: status.group, connected: true });
                        }
                        const generator = getDataGenerator(deviceId);
                        const data = generator();
                        group.sendData(data);
                        socket.emit('data_sent', {
                            deviceId: deviceId,
                            data: data,
                            timestamp: new Date().toISOString()
                        });
                    }
                }
            }
        } catch (error) {
            socket.emit('error', { message: error.message });
        }
    });

    // 断开连接组
    socket.on('disconnect_group', (data) => {
        const { group } = data;
        const connectionGroup = connectionGroups.get(group);
        if (connectionGroup) {
            manualDisconnectedGroups.add(group);
            connectionGroup.disconnect();
            
            // 更新该组内所有设备状态
            deviceStatus.forEach((status, deviceId) => {
                if (status.group === group) {
                    autoSuppressedDevices.add(deviceId);
                    status.running = false;
                    socket.emit('device_status_changed', { deviceId, running: false });
                }
            });
            
            socket.emit('connection_status', { group, connected: false });
        }
    });

    socket.on('disconnect', () => {
        console.log('客户端断开连接');
    });
});


// 更新设备配置
app.post('/api/config', (req, res) => {
    const success = saveDeviceConfig(req.body);
    res.json({ success });
});
// 获取设备配置
app.get('/api/config', (req, res) => {
    const config = readDeviceConfig();
    res.json(config);
});
// 数据生成器接口调用
app.get('/api/data/:deviceId', (req, res) => {
    const deviceId = parseInt(req.params.deviceId);
    const dataGenerator = getDataGenerator(deviceId);
    res.json(dataGenerator());
});

//创建主页
app.get('/', (req, res) => {
    res.sendFile(path.join(__dirname, 'public', 'index.html'));
});
// 启动服务器
const PORT = process.env.PORT || 3000;
server.listen(PORT, () => {
    console.log(`TCP模拟器服务器运行在 http://localhost:${PORT}`);
    if (AUTO_DEMO) {
        console.log('AUTO_DEMO=1：启动课程演示自动模拟，全部设备将自动连接并周期发送');
        setTimeout(() => {
            runAutoDemo().catch((error) => console.error('自动演示启动失败:', error.message));
        }, 5000);
        setInterval(() => {
            runAutoDemo().catch((error) => console.error('自动演示重连检查失败:', error.message));
        }, 10000);
    } else {
        console.log('AUTO_DEMO=0：手工模式，请在页面点击设备按钮');
    }
});