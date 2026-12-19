const express = require('express');
const router = express.Router();
const { authenticateToken } = require('../middleware/auth');
const { isPostgres, financialPeriod, query } = require('../models/database');

const WEEKDAYS_PT = ['Dom', 'Seg', 'Ter', 'Qua', 'Qui', 'Sex', 'Sáb'];
const MONTHS_SHORT_PT = ['Jan', 'Fev', 'Mar', 'Abr', 'Mai', 'Jun', 'Jul', 'Ago', 'Set', 'Out', 'Nov', 'Dez'];

function getLisbonDateParts(date = new Date()) {
  const parts = new Intl.DateTimeFormat('en-CA', {
    timeZone: 'Europe/Lisbon',
    year: 'numeric',
    month: '2-digit',
    day: '2-digit',
    hour: '2-digit',
    minute: '2-digit',
    hour12: false
  }).formatToParts(date);

  const get = (type) => parts.find(p => p.type === type)?.value || '00';
  const year = parseInt(get('year'), 10);
  const month = parseInt(get('month'), 10);
  const day = parseInt(get('day'), 10);
  const hour = get('hour') === '24' ? '00' : get('hour');
  const minute = get('minute');

  return { year, month, day, hour, minute };
}

function formatIsoDate(utcDate) {
  return utcDate.toISOString().split('T')[0];
}

function formatDayMonth(utcDate) {
  const d = String(utcDate.getUTCDate()).padStart(2, '0');
  const m = String(utcDate.getUTCMonth() + 1).padStart(2, '0');
  return `${d}/${m}`;
}

function formatDayMonthText(utcDate) {
  const d = String(utcDate.getUTCDate()).padStart(2, '0');
  const m = MONTHS_SHORT_PT[utcDate.getUTCMonth()];
  return `${d} ${m}`;
}

function getPreviousBusinessDay(utcDate) {
  const d = new Date(utcDate.getTime());
  d.setUTCDate(d.getUTCDate() - 1);
  while (d.getUTCDay() === 0 || d.getUTCDay() === 6) {
    d.setUTCDate(d.getUTCDate() - 1);
  }
  return d;
}

function getNextBusinessDay(utcDate) {
  const d = new Date(utcDate.getTime());
  d.setUTCDate(d.getUTCDate() + 1);
  while (d.getUTCDay() === 0 || d.getUTCDay() === 6) {
    d.setUTCDate(d.getUTCDate() + 1);
  }
  return d;
}

function buildDayBucket(utcDate, rows) {
  const iso = formatIsoDate(utcDate);
  const items = rows
    .filter(r => r.debit_date === iso)
    .sort((a, b) => {
      if (a.paid !== b.paid) return a.paid - b.paid; // por pagar primeiro
      return String(a.description || '').localeCompare(String(b.description || ''), 'pt');
    });

  const totalCents = items.reduce((sum, r) => sum + (Number(r.amount_cents) || 0), 0);
  const unpaidCount = items.filter(r => Number(r.paid) === 0).length;

  return {
    date: iso,
    label: formatDayMonth(utcDate),
    weekday: WEEKDAYS_PT[utcDate.getUTCDay()],
    count: items.length,
    unpaidCount,
    totalCents,
    items: items.slice(0, 10).map(r => ({
      id: r.id,
      description: r.description,
      amountCents: Number(r.amount_cents) || 0,
      paid: Number(r.paid) === 1,
      fixedAmount: Number(r.fixed_amount) === 1
    }))
  };
}

// GET /api/widget/summary — Endpoint leve só de leitura para os widgets Android
// Reutiliza o JWT existente (sem tabelas ou colunas extra na base de dados)
router.get('/summary', authenticateToken, async (req, res) => {
  try {
    const userId = req.user.id;
    const canSeePrivate = req.user?.role === 'admin_private';
    const privateFilter = canSeePrivate ? '' : ' AND (is_private = 0 OR is_private IS NULL)';

    const lisbon = getLisbonDateParts(new Date());
    const todayUtc = new Date(Date.UTC(lisbon.year, lisbon.month - 1, lisbon.day));
    const prevBizUtc = getPreviousBusinessDay(todayUtc);
    const nextBizUtc = getNextBusinessDay(todayUtc);

    const prevIso = formatIsoDate(prevBizUtc);
    const todayIso = formatIsoDate(todayUtc);
    const nextIso = formatIsoDate(nextBizUtc);

    // Determinar o ciclo financeiro atual (21 a 20) com base na data de Lisboa
    let periodStartMonth;
    if (lisbon.day >= 21) {
      periodStartMonth = `${lisbon.year}-${String(lisbon.month).padStart(2, '0')}`;
    } else {
      const prevM = new Date(Date.UTC(lisbon.year, lisbon.month - 2, 1));
      periodStartMonth = `${prevM.getUTCFullYear()}-${String(prevM.getUTCMonth() + 1).padStart(2, '0')}`;
    }
    const period = financialPeriod(periodStartMonth);
    const periodStartIso = formatIsoDate(period.start);
    const periodEndIso = formatIsoDate(period.end);

    // Buscar despesas dos 3 dias (anterior útil, hoje, próximo útil)
    const daysSql = isPostgres
      ? `SELECT id, description, amount_cents, debit_date, paid, fixed_amount
         FROM expenses
         WHERE user_id = $1 AND debit_date IN ($2, $3, $4)${privateFilter}
         ORDER BY debit_date, paid, description`
      : `SELECT id, description, amount_cents, debit_date, paid, fixed_amount
         FROM expenses
         WHERE user_id = ? AND debit_date IN (?, ?, ?)${privateFilter}
         ORDER BY debit_date, paid, description`;

    const daysResult = await query(daysSql, [userId, prevIso, todayIso, nextIso]);
    const dayRows = isPostgres ? (daysResult.rows || []) : daysResult;

    // Buscar resumo do ciclo financeiro atual (pago vs falta pagar)
    const cycleSql = isPostgres
      ? `SELECT amount_cents, paid
         FROM expenses
         WHERE user_id = $1 AND debit_date BETWEEN $2 AND $3${privateFilter}`
      : `SELECT amount_cents, paid
         FROM expenses
         WHERE user_id = ? AND debit_date BETWEEN ? AND ?${privateFilter}`;

    const cycleResult = await query(cycleSql, [userId, periodStartIso, periodEndIso]);
    const cycleRows = isPostgres ? (cycleResult.rows || []) : cycleResult;

    let paidTotalCents = 0;
    let paidCount = 0;
    let unpaidTotalCents = 0;
    let unpaidCount = 0;
    let noValueCount = 0;

    for (const row of cycleRows) {
      const amt = Number(row.amount_cents) || 0;
      if (Number(row.paid) === 1) {
        paidTotalCents += amt;
        paidCount++;
      } else {
        unpaidTotalCents += amt;
        unpaidCount++;
        if (amt === 0) noValueCount++;
      }
    }

    const totalCents = paidTotalCents + unpaidTotalCents;
    const paidPercent = totalCents > 0 ? Math.round((paidTotalCents / totalCents) * 100) : 0;

    res.setHeader('Cache-Control', 'no-store');
    res.json({
      updatedAt: new Date().toISOString(),
      updatedTimeLabel: `${lisbon.hour}:${lisbon.minute}`,
      days: {
        prev: buildDayBucket(prevBizUtc, dayRows),
        today: buildDayBucket(todayUtc, dayRows),
        next: buildDayBucket(nextBizUtc, dayRows)
      },
      cycle: {
        periodLabel: `${formatDayMonthText(period.start)} - ${formatDayMonthText(period.end)}`,
        todayLabel: formatDayMonth(todayUtc),
        paidTotalCents,
        paidCount,
        unpaidTotalCents,
        unpaidCount,
        noValueCount,
        totalCents,
        paidPercent
      }
    });
  } catch (error) {
    console.error('Widget summary error:', error);
    res.status(500).json({ error: 'Falha ao carregar resumo para o widget' });
  }
});

module.exports = router;
