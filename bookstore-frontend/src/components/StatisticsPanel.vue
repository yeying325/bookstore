<template>
  <section class="statistics-panel" aria-label="数据统计">
    <div class="stats-toolbar">
      <p class="stats-lead">
        汇总全部账号的成功购买记录，展示标签售卖占比以及每一笔购买的账号、时间、书籍与消费金额。
      </p>
      <button type="button" class="refresh-btn" :disabled="loading" @click="loadStatistics">
        {{ loading ? '加载中...' : '↻ 刷新数据' }}
      </button>
    </div>

    <div v-if="loading" class="stats-state">
      <span class="state-dot"></span>
      正在汇总购买数据...
    </div>

    <div v-else-if="error" class="stats-state error-state">
      <p>{{ error }}</p>
      <button type="button" class="retry-btn" @click="loadStatistics">重新加载</button>
    </div>

    <template v-else>
      <!-- 成交概览 -->
      <div class="summary-grid">
        <div class="summary-card orders">
          <span class="summary-icon" aria-hidden="true">🧾</span>
          <div>
            <p>成交订单</p>
            <strong>{{ summary.orderCount }}<small> 笔</small></strong>
          </div>
        </div>
        <div class="summary-card quantity">
          <span class="summary-icon" aria-hidden="true">📚</span>
          <div>
            <p>售出总件数</p>
            <strong>{{ summary.totalQuantity }}<small> 件</small></strong>
          </div>
        </div>
        <div class="summary-card revenue">
          <span class="summary-icon" aria-hidden="true">💰</span>
          <div>
            <p>销售总金额</p>
            <strong>{{ formatPrice(summary.totalAmount) }}</strong>
          </div>
        </div>
        <div class="summary-card buyers">
          <span class="summary-icon" aria-hidden="true">👥</span>
          <div>
            <p>购买账号数</p>
            <strong>{{ summary.buyerCount }}<small> 个</small></strong>
          </div>
        </div>
      </div>

      <!-- 标签售卖占比饼图 -->
      <section class="stats-card chart-card">
        <div class="card-head">
          <div>
            <h4>标签售卖占比</h4>
            <p>按购买明细中的实际售出数量统计各标签的销售贡献</p>
          </div>
          <span class="period-pill">全部成交记录</span>
        </div>

        <div v-if="tagStats.length === 0" class="empty-state">
          <span aria-hidden="true">📊</span>
          <p class="empty-title">暂无销售数据</p>
          <p>还没有成功结算的购买记录，产生成交后这里会自动生成标签售卖占比饼图。</p>
        </div>

        <div v-else class="chart-layout">
          <div class="pie-wrap">
            <svg
              class="pie-svg"
              viewBox="0 0 240 240"
              role="img"
              :aria-label="`标签售卖占比饼图，共 ${tagStats.length} 个分类`"
            >
              <template v-if="pieSegments.length === 1">
                <circle cx="120" cy="120" r="100" :fill="pieSegments[0].color">
                  <title>{{ pieSegments[0].tag }}：{{ formatPercent(pieSegments[0].percentage) }}%</title>
                </circle>
              </template>
              <template v-else>
                <path
                  v-for="segment in pieSegments"
                  :key="segment.tag"
                  :d="segment.path"
                  :fill="segment.color"
                  stroke="#ffffff"
                  stroke-width="2"
                  stroke-linejoin="round"
                >
                  <title>{{ segment.tag }}：{{ formatPercent(segment.percentage) }}%</title>
                </path>
              </template>
            </svg>
            <p class="pie-caption">共 {{ tagStats.length }} 个标签分类</p>
          </div>

          <div class="legend" aria-label="标签图例">
            <div class="legend-row legend-head">
              <span>标签</span>
              <span>标签销量</span>
              <span>售卖占比</span>
            </div>
            <div v-for="item in tagStats" :key="item.tag" class="legend-row">
              <span class="legend-tag">
                <i :style="{ backgroundColor: item.color }"></i>
                <b>{{ item.tag }}</b>
              </span>
              <span class="legend-qty">{{ formatQuantity(item.salesQuantity) }} 本</span>
              <span class="legend-percent">{{ formatPercent(item.percentage) }}%</span>
            </div>
          </div>
        </div>

        <p class="chart-note">
          <b>统计口径：</b>
          一本书有多个标签时，每卖出一本，它的每个标签都完整计 1 本，不做均分。例如一本书有 2 个标签且卖出 3 本，则两个标签各计 3 本。无标签书籍归入“未分类”，已下架书籍归入“已下架”。因此标签销量之和可能大于实际售出件数；售卖占比 = 该标签销量 ÷ 所有标签销量合计，图例百分比四舍五入保留两位小数，合计可能有 0.01 个百分点的舍入差。
        </p>
      </section>

      <!-- 全部账号购买明细 -->
      <section class="stats-card detail-card">
        <div class="card-head">
          <div>
            <h4>购买明细</h4>
            <p>记录每个账号在什么时间买了哪本书、买了多少、花了多少钱</p>
          </div>
          <span class="detail-count">共 {{ summary.orderCount }} 笔订单 · {{ detailRows.length }} 条书籍明细</span>
        </div>

        <div v-if="detailRows.length === 0" class="empty-state compact">
          <span aria-hidden="true">🧾</span>
          <p class="empty-title">还没有购买明细</p>
          <p>任意账号完成购物车结算后，这里会立即出现对应的账号、时间和消费记录。</p>
        </div>

        <div v-else class="table-wrap">
          <table class="detail-table">
            <caption class="visually-hidden">全部账号购买明细</caption>
            <thead>
              <tr>
                <th>购买时间</th>
                <th>账号</th>
                <th>订单</th>
                <th>购买书籍</th>
                <th class="num">单价</th>
                <th class="num">数量</th>
                <th class="num">消费小计</th>
                <th class="num">整单合计</th>
              </tr>
            </thead>
            <tbody>
              <tr
                v-for="row in detailRows"
                :key="row.key"
                :class="{ 'order-first': row.firstInOrder }"
              >
                <td class="time-cell">{{ formatDateTime(row.purchaseTime) }}</td>
                <td><span class="account-pill">{{ row.username }}</span></td>
                <td class="order-no">#{{ row.purchaseId }}</td>
                <td>
                  <span class="detail-book">{{ row.bookTitle }}</span>
                  <span v-if="!row.bookId" class="removed-tag">已下架</span>
                </td>
                <td class="num">{{ formatPrice(row.unitPrice) }}</td>
                <td class="num quantity-cell">× {{ row.quantity }}</td>
                <td class="num subtotal-cell">{{ formatPrice(row.subtotal) }}</td>
                <td class="num order-total-cell">
                  <template v-if="row.firstInOrder">
                    <strong>{{ formatPrice(row.orderTotal) }}</strong>
                    <small>整单 {{ row.orderQuantity }} 件</small>
                  </template>
                  <span v-else class="same-order">同上单</span>
                </td>
              </tr>
            </tbody>
          </table>
        </div>
      </section>
    </template>
  </section>
</template>

<script setup>
import { computed, onMounted, ref } from 'vue'
import { getStatistics, getStatisticsErrorMessage } from '../services/statistics'

const props = defineProps({
  adminToken: {
    type: String,
    default: ''
  }
})

const PALETTE = [
  '#3498db', '#e67e22', '#9b59b6', '#1abc9c', '#e74c3c', '#f1c40f',
  '#2ecc71', '#34495e', '#e84393', '#16a085', '#d35400', '#7f8c8d'
]

const CENTER = 120
const RADIUS = 100

const loading = ref(true)
const error = ref('')
const statistics = ref(null)

const summary = computed(() => ({
  orderCount: 0,
  totalQuantity: 0,
  totalAmount: 0,
  buyerCount: 0,
  ...(statistics.value?.summary || {})
}))

const tagStats = computed(() => {
  const rows = Array.isArray(statistics.value?.tagStats) ? statistics.value.tagStats : []
  return rows
    .filter(row => Number(row.salesQuantity) > 0)
    .map((row, index) => ({
      ...row,
      color: PALETTE[index % PALETTE.length]
    }))
})

const purchaseDetails = computed(() => {
  return Array.isArray(statistics.value?.purchaseDetails) ? statistics.value.purchaseDetails : []
})

// 把每笔订单里的每本书展开成表格行，同一订单共用订单号和整单合计
const detailRows = computed(() => {
  const rows = []
  for (const order of purchaseDetails.value) {
    const items = Array.isArray(order.items) ? order.items : []
    items.forEach((item, index) => {
      rows.push({
        key: `${order.purchaseId}-${item.id ?? index}`,
        purchaseId: order.purchaseId,
        username: order.username,
        purchaseTime: order.purchaseTime,
        bookId: item.bookId,
        bookTitle: item.bookTitle,
        unitPrice: item.unitPrice,
        quantity: item.quantity,
        subtotal: item.subtotal,
        orderTotal: order.totalAmount,
        orderQuantity: order.totalQuantity,
        firstInOrder: index === 0
      })
    })
  }
  return rows
})

const polarPoint = (angle) => {
  const radians = (angle * Math.PI) / 180
  return {
    x: CENTER + RADIUS * Math.cos(radians),
    y: CENTER + RADIUS * Math.sin(radians)
  }
}

// 把统计占比换算成 SVG 扇形路径：从正上方（-90°）开始顺时针绘制
const pieSegments = computed(() => {
  const rows = tagStats.value
  const total = rows.reduce((sum, row) => sum + Number(row.salesQuantity || 0), 0)
  if (total <= 0) {
    return []
  }
  let angle = -90
  return rows.map((row, index) => {
    const start = angle
    const sweep = (Number(row.salesQuantity) / total) * 360
    // 最后一段固定收在 270°，避免小数舍入导致首尾出现缝隙
    const end = index === rows.length - 1 ? 270 : start + sweep
    angle = end
    const from = polarPoint(start)
    const to = polarPoint(end)
    const largeArc = sweep > 180 ? 1 : 0
    const path = rows.length === 1
      ? ''
      : `M ${CENTER} ${CENTER} L ${from.x} ${from.y} A ${RADIUS} ${RADIUS} 0 ${largeArc} 1 ${to.x} ${to.y} Z`
    return { ...row, path }
  })
})

const loadStatistics = async () => {
  loading.value = true
  error.value = ''
  try {
    statistics.value = await getStatistics(props.adminToken)
  } catch (err) {
    console.error('加载数据统计出错:', err)
    error.value = getStatisticsErrorMessage(err, '统计数据加载失败，请确认后端服务已启动')
  } finally {
    loading.value = false
  }
}

const formatPrice = (value) => {
  const amount = Number(value)
  return Number.isFinite(amount) ? `¥${amount.toFixed(2)}` : `¥${value}`
}

const formatQuantity = (value) => {
  const number = Number(value)
  if (!Number.isFinite(number)) {
    return value
  }
  return Number.isInteger(number) ? String(number) : number.toFixed(2).replace(/\.?0+$/, '')
}

const formatPercent = (value) => {
  const number = Number(value)
  return Number.isFinite(number) ? number.toFixed(2).replace(/\.?0+$/, '') : value
}

// 直接展示后端 LocalDateTime 的年月日时分秒，不做浏览器时区换算
const formatDateTime = (value) => {
  if (!value) {
    return '--'
  }
  const text = String(value).replace('T', ' ')
  return text.length >= 19 ? text.slice(0, 19) : text
}

onMounted(loadStatistics)
</script>

<style scoped>
.statistics-panel {
  max-width: 1080px;
  color: #4a5568;
  text-align: left;
}

.stats-toolbar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 18px;
  margin: -8px 0 18px;
}

.stats-lead {
  margin: 0;
  color: #7f8c8d;
  font-size: 13px;
  line-height: 1.7;
}

.refresh-btn,
.retry-btn {
  flex-shrink: 0;
  padding: 7px 14px;
  color: #2980b9;
  background: rgba(255, 255, 255, 0.96);
  border: 1px solid #b8d9ef;
  border-radius: 7px;
  font: inherit;
  font-size: 13px;
  cursor: pointer;
  transition: all 0.2s;
}

.refresh-btn:hover:not(:disabled),
.retry-btn:hover {
  color: #fff;
  background: #3498db;
  border-color: #3498db;
}

.refresh-btn:disabled {
  opacity: 0.6;
  cursor: wait;
}

.stats-state {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 22px 24px;
  color: #7f8c8d;
  background: rgba(255, 255, 255, 0.96);
  border: 1px solid #e6eaf0;
  border-radius: 12px;
  font-size: 14px;
}

.state-dot {
  width: 8px;
  height: 8px;
  border-radius: 50%;
  background: #3498db;
  box-shadow: 0 0 0 4px rgba(52, 152, 219, 0.15);
}

.error-state {
  flex-direction: column;
  align-items: flex-start;
  color: #c0392b;
  background: #fff7f6;
  border-color: #f3c1bb;
}

.error-state p {
  margin: 0;
  line-height: 1.6;
}

.retry-btn {
  color: #fff;
  background: #3498db;
  border-color: #3498db;
}

/* 成交概览 */
.summary-grid {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 14px;
  margin-bottom: 20px;
}

.summary-card {
  position: relative;
  display: flex;
  align-items: center;
  gap: 12px;
  overflow: hidden;
  padding: 16px 17px;
  background: rgba(255, 255, 255, 0.96);
  border-radius: 13px;
  box-shadow: 0 4px 14px rgba(0, 0, 0, 0.06);
}

.summary-card::before {
  content: '';
  position: absolute;
  top: 0;
  bottom: 0;
  left: 0;
  width: 4px;
  background: #3498db;
}

.summary-card.quantity::before {
  background: #1abc9c;
}

.summary-card.revenue::before {
  background: #e67e22;
}

.summary-card.buyers::before {
  background: #9b59b6;
}

.summary-icon {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
  width: 40px;
  height: 40px;
  background: #eef5fb;
  border-radius: 10px;
  font-size: 20px;
}

.summary-card.quantity .summary-icon {
  background: #e9f8f4;
}

.summary-card.revenue .summary-icon {
  background: #fff3e8;
}

.summary-card.buyers .summary-icon {
  background: #f5eef9;
}

.summary-card p {
  margin: 0 0 3px;
  color: #8a96a3;
  font-size: 12px;
}

.summary-card strong {
  color: #2c3e50;
  font-size: 22px;
  line-height: 1.2;
  font-variant-numeric: tabular-nums;
  white-space: nowrap;
}

.summary-card strong small {
  color: #7f8c8d;
  font-size: 12px;
  font-weight: 500;
}

.summary-card.orders strong {
  color: #2471a3;
}

.summary-card.quantity strong {
  color: #117a65;
}

.summary-card.revenue strong {
  color: #ca6f1e;
}

.summary-card.buyers strong {
  color: #7d3c98;
}

/* 通用卡片 */
.stats-card {
  margin-bottom: 20px;
  padding: 22px 24px;
  background: rgba(255, 255, 255, 0.96);
  border-radius: 14px;
  box-shadow: 0 4px 16px rgba(0, 0, 0, 0.06);
}

.card-head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 16px;
  margin-bottom: 16px;
  padding-bottom: 14px;
  border-bottom: 1px solid #edf0f4;
}

.card-head h4 {
  margin: 0 0 4px;
  color: #2c3e50;
  font-size: 17px;
}

.card-head p {
  margin: 0;
  color: #95a0ad;
  font-size: 12px;
  line-height: 1.6;
}

.period-pill,
.detail-count {
  flex-shrink: 0;
  padding: 4px 10px;
  color: #7d3c98;
  background: #f3eaf8;
  border-radius: 999px;
  font-size: 12px;
}

.detail-count {
  color: #2471a3;
  background: #eaf4fc;
}

.empty-state {
  padding: 34px 14px 28px;
  color: #95a0ad;
  font-size: 13px;
  line-height: 1.7;
  text-align: center;
}

.empty-state.compact {
  padding: 24px 14px 18px;
}

.empty-state > span {
  display: block;
  margin-bottom: 8px;
  font-size: 32px;
}

.empty-state .empty-title {
  margin: 0 0 4px;
  color: #34495e;
  font-size: 15px;
  font-weight: 700;
}

/* 饼图与图例 */
.chart-layout {
  display: grid;
  grid-template-columns: minmax(220px, 290px) minmax(0, 1fr);
  align-items: center;
  gap: 34px;
  padding: 4px 4px 10px;
}

.pie-wrap {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 8px;
}

.pie-svg {
  width: 100%;
  max-width: 270px;
  height: auto;
  overflow: visible;
  filter: drop-shadow(0 7px 10px rgba(44, 62, 80, 0.12));
}

.pie-svg path {
  transition: opacity 0.2s;
}

.pie-svg path:hover {
  opacity: 0.82;
}

.pie-caption {
  margin: 0;
  color: #95a0ad;
  font-size: 12px;
}

.legend {
  min-width: 0;
}

.legend-row {
  display: grid;
  grid-template-columns: minmax(120px, 1fr) 104px 92px;
  align-items: center;
  gap: 10px;
  padding: 10px 6px;
  border-bottom: 1px solid #f0f2f5;
  font-size: 13px;
}

.legend-row:last-child {
  border-bottom: none;
}

.legend-head {
  padding-top: 0;
  padding-bottom: 8px;
  color: #95a0ad;
  font-size: 11px;
  letter-spacing: 0.3px;
}

.legend-head span:nth-child(n + 2),
.legend-qty,
.legend-percent {
  text-align: right;
  font-variant-numeric: tabular-nums;
}

.legend-tag {
  display: inline-flex;
  align-items: center;
  gap: 9px;
  min-width: 0;
}

.legend-tag i {
  flex-shrink: 0;
  width: 11px;
  height: 11px;
  border-radius: 3px;
  box-shadow: 0 0 0 2px rgba(0, 0, 0, 0.04);
}

.legend-tag b {
  overflow: hidden;
  color: #34495e;
  font-weight: 600;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.legend-qty {
  color: #7f8c8d;
  font-size: 12px;
}

.legend-percent {
  color: #2c3e50;
  font-weight: 700;
}

.chart-note {
  margin: 14px 0 0;
  padding: 11px 14px;
  color: #7f8c8d;
  background: #f8fafc;
  border: 1px solid #eef2f6;
  border-radius: 8px;
  font-size: 12px;
  line-height: 1.75;
}

.chart-note b {
  color: #5d6d7e;
}

/* 购买明细表 */
.table-wrap {
  overflow-x: auto;
  border: 1px solid #edf0f4;
  border-radius: 10px;
}

.detail-table {
  width: 100%;
  min-width: 880px;
  border-collapse: collapse;
  font-size: 12.5px;
}

.detail-table th {
  padding: 11px 12px;
  color: #7f8c8d;
  background: #f8fafc;
  border-bottom: 1px solid #e9edf2;
  font-size: 12px;
  font-weight: 600;
  text-align: left;
  white-space: nowrap;
}

.detail-table td {
  padding: 12px;
  color: #4a5568;
  border-bottom: 1px solid #f0f2f5;
  vertical-align: middle;
}

.detail-table tbody tr:last-child td {
  border-bottom: none;
}

.detail-table tbody tr:hover td {
  background: #fcfdfe;
}

.detail-table tbody tr.order-first td {
  border-top: 1px solid #dfe7ee;
}

.detail-table tbody tr:first-child td {
  border-top: none;
}

.detail-table .num {
  text-align: right;
  font-variant-numeric: tabular-nums;
  white-space: nowrap;
}

.time-cell {
  color: #34495e !important;
  font-family: Consolas, Monaco, 'Courier New', monospace;
  font-size: 12px;
  white-space: nowrap;
}

.account-pill {
  display: inline-block;
  max-width: 128px;
  overflow: hidden;
  padding: 2px 8px;
  color: #2471a3;
  background: #eaf4fc;
  border-radius: 5px;
  font-weight: 600;
  text-overflow: ellipsis;
  white-space: nowrap;
  vertical-align: middle;
}

.order-no {
  color: #95a0ad !important;
  font-family: Consolas, Monaco, monospace;
  white-space: nowrap;
}

.detail-book {
  color: #2c3e50;
  font-weight: 600;
}

.removed-tag {
  display: inline-block;
  margin-left: 6px;
  padding: 1px 6px;
  color: #8d97a4;
  background: #eef1f4;
  border-radius: 999px;
  font-size: 11px;
  font-weight: 400;
  white-space: nowrap;
}

.quantity-cell {
  color: #5d6d7e !important;
}

.subtotal-cell {
  color: #2c3e50 !important;
  font-weight: 700;
}

.order-total-cell strong {
  display: block;
  color: #d35400;
  font-size: 13.5px;
}

.order-total-cell small {
  display: block;
  margin-top: 2px;
  color: #95a0ad;
  font-size: 10.5px;
  font-weight: 400;
}

.same-order {
  color: #b3bcc6;
  font-size: 11px;
}

.visually-hidden {
  position: absolute;
  width: 1px;
  height: 1px;
  padding: 0;
  margin: -1px;
  overflow: hidden;
  clip: rect(0, 0, 0, 0);
  white-space: nowrap;
  border: 0;
}

@media (max-width: 980px) {
  .summary-grid {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
}

@media (max-width: 760px) {
  .stats-toolbar {
    align-items: flex-start;
    flex-direction: column;
    gap: 10px;
  }

  .stats-card {
    padding: 17px 15px;
  }

  .card-head {
    flex-direction: column;
    gap: 8px;
  }

  .chart-layout {
    grid-template-columns: minmax(0, 1fr);
    gap: 18px;
  }

  .pie-svg {
    max-width: 230px;
  }

  .legend-row {
    grid-template-columns: minmax(90px, 1fr) 82px 76px;
    padding-right: 0;
    padding-left: 0;
    font-size: 12px;
  }
}

@media (max-width: 520px) {
  .summary-grid {
    grid-template-columns: minmax(0, 1fr);
  }
}
</style>
