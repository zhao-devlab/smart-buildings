// 数据生成器 - 根据配置生成数据
//随机数生成器
function getRandomInRange(min, max, fixed = 2) {
    return Number((Math.random() * (max - min) + min).toFixed(fixed));
}
//时间生成器
function getCurrentTime() {
    return new Date().toLocaleString('zh-CN', {
        year: 'numeric',
        month: '2-digit',
        day: '2-digit',
        hour: '2-digit',
        minute: '2-digit',
        second: '2-digit',
        hour12: false
    }).replace(/\//g, '-');
}
// 塔吊数据生成
function generateTowerCraneWorkData(config) {
    // 获取起始和结束时间
    const startTime = getCurrentTime();
    const endTime = new Date(Date.now() + 45 * 60 * 1000).toLocaleString('zh-CN', {
        year: 'numeric',
        month: '2-digit',
        day: '2-digit',
        hour: '2-digit',
        minute: '2-digit',
        second: '2-digit',
        hour12: false
    }).replace(/\//g, '-');
    // 返回塔吊数据，根据配置生成数据
    return {
        "code": config.code,
        "id": config.id,
        "properties": {
            "liftingPointHeight": getRandomInRange(config.minHeight.min, config.minHeight.max),
            "liftingPointHeightUnload": getRandomInRange(config.maxHeight.min, config.maxHeight.max),
            "liftingPointRadius": getRandomInRange(config.minRadius.min, config.minRadius.max),
            "liftingPointRadiusUnload": getRandomInRange(config.maxRadius.min, config.maxRadius.max),
            "startAngle": getRandomInRange(config.startAngle.min, config.startAngle.max),
            "endAngle": getRandomInRange(config.endAngle.min, config.endAngle.max),
            "maxPercent": getRandomInRange(config.maxPercent.min, config.maxPercent.max),
            "maxWindSpeed": getRandomInRange(config.maxWindSpeed.min, config.maxWindSpeed.max),
            "weight": getRandomInRange(config.weight.min, config.weight.max),
            "minRadius": getRandomInRange(config.minRadius.min, config.minRadius.max),
            "maxRadius": getRandomInRange(config.maxRadius.min, config.maxRadius.max),
            "minHeight": getRandomInRange(config.minHeight.min, config.minHeight.max),
            "maxHeight": getRandomInRange(config.maxHeight.min, config.maxHeight.max),
            "startTime": startTime,
            "endTime": endTime
        }
    };
}

function generateTowerCraneRealTimeData(config) {
    return {
        "code": config.code,
        "id": config.id,
        "properties": {
            "monitorTime": getCurrentTime(),
            "rotation": getRandomInRange(config.rotation.min, config.rotation.max),
            "heightAlarm": "0",
            "weight": getRandomInRange(config.weight.min, config.weight.max),
            "momentAlarm": "0",
            "windSpeedAlarm": "0",
            "equipmentId": 1001,
            "noAlarm": "0",
            "weightAlarm": Math.random() > 0.8 ? "2" : "0",
            "moment": getRandomInRange(config.moment.min, config.moment.max, 5),
            "amplitude": getRandomInRange(config.amplitude.min, config.amplitude.max),
            "windSpeed": getRandomInRange(config.windSpeed.min, config.windSpeed.max),
            "obliguity": getRandomInRange(config.obliquity.min, config.obliquity.max),
            "height": getRandomInRange(config.height.min, config.height.max)
        }
    };
}

function generateElevatorWorkData(config) {
    const startTime = getCurrentTime();
    const endTime = new Date(Date.now() + 5 * 60 * 1000).toLocaleString('zh-CN', {
        year: 'numeric',
        month: '2-digit',
        day: '2-digit',
        hour: '2-digit',
        minute: '2-digit',
        second: '2-digit',
        hour12: false
    }).replace(/\//g, '-');

    return {
        "code": config.code,
        "id": config.id,
        "properties": {
            "angleY": getRandomInRange(config.angleY.min, config.angleY.max),
            "endFloor": Math.floor(getRandomInRange(config.endFloor.min, config.endFloor.max)),
            "weight": getRandomInRange(config.weight.min, config.weight.max),
            "speed": getRandomInRange(config.speed.min, config.speed.max),
            "startHeight": getRandomInRange(config.startHeight.min, config.startHeight.max),
            "endHeight": getRandomInRange(config.endHeight.min, config.endHeight.max),
            "createTime": getCurrentTime(),
            "angle": getRandomInRange(config.angle.min, config.angle.max),
            "startTime": startTime,
            "endTime": endTime,
            "startFloor": Math.floor(getRandomInRange(config.startFloor.min, config.startFloor.max)),
            "numberOfPeople": Math.floor(getRandomInRange(config.numberOfPeople.min, config.numberOfPeople.max)),
            "remarks": "Normal operation",
            "wind": getRandomInRange(config.wind.min, config.wind.max),
            "height": getRandomInRange(config.height.min, config.height.max),
            "direction": Math.random() > 0.5 ? "up" : "down"
        }
    };
}

function generateElevatorData(config) {
    return {
        "code": config.code,
        "id": config.id,
        "properties": {
            "monitorTime": getCurrentTime(),
            "weightPercent": getRandomInRange(config.weightPercent.min, config.weightPercent.max),
            "weight": getRandomInRange(config.weight.min, config.weight.max),
            "liftingDirection": "2",
            "beforeLock": "0",
            "speed": getRandomInRange(config.speed.min, config.speed.max),
            "startHeight": getRandomInRange(config.startHeight.min, config.startHeight.max),
            "endHeight": getRandomInRange(config.endHeight.min, config.endHeight.max),
            "avgSpeed": getRandomInRange(config.avgSpeed.min, config.avgSpeed.max),
            "xAngle": getRandomInRange(config.xAngle.min, config.xAngle.max),
            "afterLock": "0",
            "yAngle": getRandomInRange(config.yAngle.min, config.yAngle.max),
            "warningState": "0",
            "numberOfPeople": Math.floor(getRandomInRange(config.numberOfPeople.min, config.numberOfPeople.max)),
            "height": Math.floor(getRandomInRange(config.height.min, config.height.max)),
            "wind": getRandomInRange(config.wind.min, config.wind.max)
        }
    };
}

function generateHighFormworkData(config) {
    return {
        "code": config.code,
        "id": config.id,
        "properties": {
            "monitorTime": getCurrentTime(),
            "tiltStatus": 1,
            "sensorStatus": 1,
            "batteryStatus": 1,
            "xAngle": getRandomInRange(config.xAngle.min, config.xAngle.max),
            "pressure": getRandomInRange(config.pressure.min, config.pressure.max),
            "yAngle": getRandomInRange(config.yAngle.min, config.yAngle.max),
            "batteryLevel": Math.floor(getRandomInRange(config.batteryLevel.min, config.batteryLevel.max)),
            "settlement": getRandomInRange(config.settlement.min, config.settlement.max)
        }
    };
}

function generateDeepFoundationPitData(config) {
    return {
        "code": config.code,
        "id": config.id,
        "properties": {
            "strain": getRandomInRange(config.strain.min, config.strain.max),
            "monitorTime": getCurrentTime(),
            "sensorStatus": 1,
            "strainStatus": 1,
            "settlementRate": getRandomInRange(config.settlementRate.min, config.settlementRate.max),
            "earthPressureStatus": 1,
            "waterLevelStatus": 1,
            "settlement": getRandomInRange(config.settlement.min, config.settlement.max),
            "horizontalDisplacement": getRandomInRange(config.horizontalDisplacement.min, config.horizontalDisplacement.max),
            "displacementStatus": 1,
            "xAngle": getRandomInRange(config.xAngle.min, config.xAngle.max),
            "earthPressure": getRandomInRange(config.earthPressure.min, config.earthPressure.max),
            "yAngle": getRandomInRange(config.yAngle.min, config.yAngle.max),
            "waterLevel": getRandomInRange(config.waterLevel.min, config.waterLevel.max)
        }
    };
}

function generateEnvironmentMonitoringData(config) {
    const windDirs = ["北风", "东北风", "东风", "东南风", "南风", "西南风", "西风", "西北风"];
    const windDir = windDirs[Math.floor(Math.random() * windDirs.length)];
    
    return {
        "code": config.code,
        "id": config.id,
        "properties": {
            "monitorTime": getCurrentTime(),
            "temp": getRandomInRange(config.temp.min, config.temp.max),
            "sensorStatus": 1,
            "humiStatus": 0,
            "pm10": getRandomInRange(config.pm10.min, config.pm10.max),
            "windDir": Math.floor(Math.random() * 360),
            "pm25Status": 1,
            "airPres": getRandomInRange(config.airPres.min, config.airPres.max),
            "tsp": getRandomInRange(config.tsp.min, config.tsp.max),
            "airPresStatus": 1,
            "noiseStatus": 1,
            "windDirDesc": windDir,
            "pm10Status": 1,
            "pm25": getRandomInRange(config.pm25.min, config.pm25.max),
            "tempStatus": 2,
            "tspStatus": 0,
            "windSpeedStatus": 1,
            "noise": getRandomInRange(config.noise.min, config.noise.max),
            "humi": getRandomInRange(config.humi.min, config.humi.max),
            "windSpeed": getRandomInRange(config.windSpeed.min, config.windSpeed.max)
        }
    };
}

function generateSprinklerData(config) {
    return {
        "code": config.code,
        "id": config.id,
        "properties": {
            "status": Math.floor(getRandomInRange(config.status.min, config.status.max)).toString()
        }
    };
}

module.exports = {
    generateTowerCraneWorkData,
    generateTowerCraneRealTimeData,
    generateElevatorWorkData,
    generateElevatorData,
    generateHighFormworkData,
    generateDeepFoundationPitData,
    generateEnvironmentMonitoringData,
    generateSprinklerData
};