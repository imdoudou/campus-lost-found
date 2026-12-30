<template>
  <div>
    <div class="section-title">
      <el-icon><DataAnalysis /></el-icon> 匹配效果评估
    </div>

    <el-card shadow="never" class="intro">
      <div class="formula">
        <b>综合匹配得分：</b>
        S(L, F) = 0.25C + 0.20P + 0.20T + 0.20D + 0.15A
      </div>
      <div class="muted intro-text">
        C：类别匹配度　P：地点相似度　T：时间接近程度　D：描述相似度（文字关键词 60% + <b>标签相似度 40%</b>）
        A：颜色 / 品牌 / 型号等辅助特征。<br />
        评估基于人工标注的模拟数据，覆盖高匹配、低匹配、属性缺失与关键属性冲突等场景，
        统计候选匹配的准确率、精确率、召回率、F1 值以及 Top-3 命中率。
        评估结论仅限定在所构造的数据范围内。
      </div>
      <el-button type="primary" :loading="loading" @click="run">
        <el-icon><VideoPlay /></el-icon> 运行评估
      </el-button>
    </el-card>

    <template v-if="result">
      <el-row :gutter="14" class="cards">
        <el-col :span="6">
          <el-card shadow="never" class="metric">
            <div class="value" style="color: #409eff">{{ result.accuracy.toFixed(2) }}%</div>
            <div class="label">准确率 (TP+TN)/总数</div>
          </el-card>
        </el-col>
        <el-col :span="6">
          <el-card shadow="never" class="metric">
            <div class="value" style="color: #67c23a">{{ result.precision.toFixed(2) }}%</div>
            <div class="label">精确率 TP/(TP+FP)</div>
          </el-card>
        </el-col>
        <el-col :span="6">
          <el-card shadow="never" class="metric">
            <div class="value" style="color: #e6a23c">{{ result.recall.toFixed(2) }}%</div>
            <div class="label">召回率 TP/(TP+FN)</div>
          </el-card>
        </el-col>
        <el-col :span="6">
          <el-card shadow="never" class="metric">
            <div class="value" style="color: #9b7fe0">{{ result.f1.toFixed(2) }}</div>
            <div class="label">F1 值</div>
          </el-card>
        </el-col>
        <el-col :span="6">
          <el-card shadow="never" class="metric">
            <div class="value" style="color: #e4606d">{{ result.top3HitRate.toFixed(2) }}%</div>
            <div class="label">Top-3 命中率（{{ result.top3Hit }} 条）</div>
          </el-card>
        </el-col>
        <el-col :span="6">
          <el-card shadow="never" class="metric">
            <div class="value" style="color: #52b3a3">{{ result.threshold }}</div>
            <div class="label">候选判定阈值（分）</div>
          </el-card>
        </el-col>
        <el-col :span="6">
          <el-card shadow="never" class="metric">
            <div class="value" style="color: #409eff">{{ result.positivePairs }} / {{ result.totalPairs }}</div>
            <div class="label">相关对数 / 标注对数</div>
          </el-card>
        </el-col>
        <el-col :span="6">
          <el-card shadow="never" class="metric">
            <div class="value" style="color: #8a94a6">
              {{ result.truePositive }}/{{ result.falsePositive }}/{{ result.falseNegative }}/{{ result.trueNegative }}
            </div>
            <div class="label">TP / FP / FN / TN</div>
          </el-card>
        </el-col>
      </el-row>

      <el-card shadow="never">
        <div class="section-title">评估明细（人工标注 vs 算法判定）</div>
        <el-table :data="result.rows" size="default">
          <el-table-column prop="lostPostId" label="失物记录" width="100" />
          <el-table-column prop="foundPostId" label="招领记录" width="100" />
          <el-table-column label="人工标注" width="110">
            <template #default="{ row }">
              <el-tag size="small" :type="row.label === 1 ? 'success' : 'info'">
                {{ row.label === 1 ? '相关' : '不相关' }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column label="算法得分" width="120">
            <template #default="{ row }">
              <b :style="{ color: row.score >= result.threshold ? '#e6a23c' : '#8a94a6' }">
                {{ row.score.toFixed(2) }}
              </b>
            </template>
          </el-table-column>
          <el-table-column label="判定结果" width="120">
            <template #default="{ row }">
              <el-tag size="small" :type="row.predictedPositive ? 'warning' : 'info'" effect="plain">
                {{ row.predictedPositive ? '进入候选' : '未达阈值' }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column label="是否一致" width="100">
            <template #default="{ row }">
              <el-tag size="small" :type="row.correct ? 'success' : 'danger'">
                {{ row.correct ? '一致' : '不一致' }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column prop="remark" label="标注说明" min-width="240" show-overflow-tooltip />
        </el-table>
      </el-card>
    </template>
  </div>
</template>

<script setup>
import { ref } from 'vue'
import { ElMessage } from 'element-plus'
import { matchApi } from '@/api'

const loading = ref(false)
const result = ref(null)

async function run() {
  loading.value = true
  try {
    result.value = await matchApi.evaluate()
    ElMessage.success(`评估完成，共使用 ${result.value.totalPairs} 组人工标注数据`)
  } finally {
    loading.value = false
  }
}
</script>

<style scoped>
.intro {
  margin-bottom: 16px;
}

.formula {
  font-size: 15px;
  color: #1f2d3d;
  margin-bottom: 10px;
}

.intro-text {
  line-height: 1.9;
  margin-bottom: 14px;
}

.cards {
  margin-bottom: 6px;
}

.metric {
  margin-bottom: 14px;
  text-align: center;
}

.metric :deep(.el-card__body) {
  padding: 16px 10px;
}

.metric .value {
  font-size: 24px;
  font-weight: 700;
}

.metric .label {
  color: #8a94a6;
  font-size: 12.5px;
  margin-top: 4px;
}
</style>
