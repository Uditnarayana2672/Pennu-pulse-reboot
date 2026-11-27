// GENERATED from config/source/{test,prod}.json by server/scripts/sync-config-base.ts. Do not edit.
import type { BaseConfig, Channel } from "../_shared/config_build.ts";

export const BASE: Record<Channel, BaseConfig> = {
  "test": {
    "meta": {
      "schemaVersion": 1,
      "configVersion": 3,
      "channel": "test",
      "issuedAt": "2026-11-17T00:00:00Z",
    },
    "modelPolicy": {
      "default": {
        "understand": [
          "local.understand",
          "cloud.small",
        ],
        "ask_reply": [
          "code",
          "local.understand",
          "cloud.small",
        ],
        "loop_turn": [
          "cloud.small",
        ],
        "explain": [
          "cloud.small",
        ],
      },
    },
    "killSwitches": {},
    "features": {
      "screens_all": [
        "free",
      ],
      "reads_basic": [
        "free",
      ],
      "mistake_check": [
        "free",
      ],
      "insights": [
        "free",
      ],
      "quotes": [
        "free",
      ],
      "tips": [
        "free",
      ],
      "sms_reader": [
        "free",
      ],
      "cloud_allowance": [
        "free",
      ],
      "slm_logging": [
        "free",
      ],
      "voice_cloud": [
        "free",
      ],
      "workflows": [
        "free",
      ],
      "open_loop": [
        "free",
      ],
      "learn": [
        "free",
      ],
      "ads": [
        "free",
      ],
      "chat_logging": [
        "free",
      ],
      "chat_setup": [
        "free",
      ],
      "chat_settings": [
        "free",
      ],
      "ai_trace_detail": [
        "free",
      ],
      "voice_local": [
        "free",
      ],
    },
    "limits": {
      "agentLoop": {
        "free": {
          "turns": 3,
          "tools": 3,
          "asks": 1,
          "revisions": 1,
          "seconds": 20,
        },
        "pro": {
          "turns": 5,
          "tools": 6,
          "asks": 2,
          "revisions": 2,
          "seconds": 30,
        },
        "max": {
          "turns": 7,
          "tools": 10,
          "asks": 2,
          "revisions": 2,
          "seconds": 40,
        },
      },
      "mistakeCheck": {
        "categoryMinEntries": 3,
        "categorySharePercent": 70,
        "extraZeroMinEntries": 3,
        "extraZeroTolerancePercent": 20,
        "keywordOutlierMinEntries": 3,
        "outlierSpreads": 4,
        "categoryOutlierMinEntries": 5,
        "categoryOutlierTimes": 5,
      },
      "budgetWarning": {
        "thresholds": [
          80,
          100,
        ],
      },
      "quotes": {
        "bigPurchaseTimes": 3,
        "repeatCount": 3,
        "repeatDays": 7,
        "smallMaxPercentOfUsual": 150,
        "minHistoryEntries": 5,
        "noRepeatDays": 30,
        "streakMilestones": [
          7,
          14,
          30,
          60,
          100,
          200,
          365,
        ],
      },
      "insights": {
        "paceMinElapsedDays": 3,
        "paceBandPercent": 5,
        "repetitionMinCount": 2,
        "repetitionDays": 7,
        "lastMonthMinDifferenceMinor": 10000,
        "streakMinDays": 3,
        "firstMinOtherEntries": 3,
        "noSpendMinDays": 2,
      },
    },
    "content": {
      "version": 1,
      "items": [
        {
          "id": "q-franklin-leak",
          "type": "quote",
          "lang": "en",
          "tags": {
            "situation": [
              "small_leaks",
            ],
            "tone": "cautionary",
          },
          "body": "Beware of little expenses; a small leak will sink a great ship.",
          "source": "Benjamin Franklin, The Way to Wealth (1758)",
        },
        {
          "id": "q-pp-essential-1",
          "type": "quote",
          "lang": "en",
          "tags": {
            "situation": [
              "essential",
            ],
            "tone": "encouraging",
          },
          "body": "Paying for what you need is not a leak. It is the plan working.",
          "source": "Penny Pulse",
        },
        {
          "id": "q-pp-essential-2",
          "type": "quote",
          "lang": "en",
          "tags": {
            "situation": [
              "essential",
            ],
            "tone": "encouraging",
          },
          "body": "Rent, bills, medicine: the basics come first, and that is exactly right.",
          "source": "Penny Pulse",
        },
        {
          "id": "q-pp-budget-1",
          "type": "quote",
          "lang": "en",
          "tags": {
            "situation": [
              "budget_crossed",
            ],
            "tone": "cautionary",
          },
          "body": "A limit is a promise to your future self. Notice it, then decide.",
          "source": "Penny Pulse",
        },
        {
          "id": "q-pp-budget-2",
          "type": "quote",
          "lang": "en",
          "tags": {
            "situation": [
              "budget_crossed",
            ],
            "tone": "reflective",
          },
          "body": "You are near the line. A short pause now keeps the rest of the month calm.",
          "source": "Penny Pulse",
        },
        {
          "id": "q-pp-big-1",
          "type": "quote",
          "lang": "en",
          "tags": {
            "situation": [
              "big_purchase",
            ],
            "tone": "reflective",
          },
          "body": "A big purchase is fine when it is chosen. Was this one chosen?",
          "source": "Penny Pulse",
        },
        {
          "id": "q-pp-big-2",
          "type": "quote",
          "lang": "en",
          "tags": {
            "situation": [
              "big_purchase",
            ],
            "tone": "reflective",
          },
          "body": "You pay once and use it for a long time. Will you still be using it?",
          "source": "Penny Pulse",
        },
        {
          "id": "q-pp-leak-1",
          "type": "quote",
          "lang": "en",
          "tags": {
            "situation": [
              "small_leaks",
            ],
            "tone": "reflective",
          },
          "body": "Small amounts add up quietly. Writing them down is how you keep them honest.",
          "source": "Penny Pulse",
        },
        {
          "id": "q-pp-leak-2",
          "type": "quote",
          "lang": "en",
          "tags": {
            "situation": [
              "small_leaks",
            ],
            "tone": "cautionary",
          },
          "body": "Fifty rupees a day is about eighteen thousand a year. Small things have long shadows.",
          "source": "Penny Pulse",
        },
        {
          "id": "q-pp-income-1",
          "type": "quote",
          "lang": "en",
          "tags": {
            "situation": [
              "income",
            ],
            "tone": "encouraging",
          },
          "body": "Money in is a chance to decide, not only to spend. Set a little aside first.",
          "source": "Penny Pulse",
        },
        {
          "id": "q-pp-income-2",
          "type": "quote",
          "lang": "en",
          "tags": {
            "situation": [
              "income",
            ],
            "tone": "encouraging",
          },
          "body": "Pay yourself first, even if it is small. Small and regular beats large and rare.",
          "source": "Penny Pulse",
        },
        {
          "id": "q-pp-milestone-1",
          "type": "quote",
          "lang": "en",
          "tags": {
            "situation": [
              "milestone",
            ],
            "tone": "celebratory",
          },
          "body": "Another day logged. Quiet habits build loud results.",
          "source": "Penny Pulse",
        },
        {
          "id": "q-pp-milestone-2",
          "type": "quote",
          "lang": "en",
          "tags": {
            "situation": [
              "milestone",
            ],
            "tone": "celebratory",
          },
          "body": "You keep showing up. That is the whole trick, and you are doing it.",
          "source": "Penny Pulse",
        },
        {
          "id": "i-pace-over",
          "type": "insight_text",
          "lang": "en",
          "tags": {
            "situation": [
              "pace_over",
            ],
          },
          "body": "{category} is at {percent}% of its limit with {elapsed}% of the month gone, a little ahead of pace.",
        },
        {
          "id": "i-pace-on",
          "type": "insight_text",
          "lang": "en",
          "tags": {
            "situation": [
              "pace_on",
            ],
          },
          "body": "{category} is at {percent}% of its limit with {elapsed}% of the month gone, right on pace.",
        },
        {
          "id": "i-pace-under",
          "type": "insight_text",
          "lang": "en",
          "tags": {
            "situation": [
              "pace_under",
            ],
          },
          "body": "{category} is at {percent}% of its limit with {elapsed}% of the month gone, comfortably under pace.",
        },
        {
          "id": "i-last-less",
          "type": "insight_text",
          "lang": "en",
          "tags": {
            "situation": [
              "vs_last_month_less",
            ],
          },
          "body": "{amount} less on {category} than at this point last month.",
        },
        {
          "id": "i-last-more",
          "type": "insight_text",
          "lang": "en",
          "tags": {
            "situation": [
              "vs_last_month_more",
            ],
          },
          "body": "{amount} more on {category} than at this point last month.",
        },
        {
          "id": "i-repeat",
          "type": "insight_text",
          "lang": "en",
          "tags": {
            "situation": [
              "repetition",
            ],
          },
          "body": "{count} {category} entries in the last {days} days.",
        },
        {
          "id": "i-streak",
          "type": "insight_text",
          "lang": "en",
          "tags": {
            "situation": [
              "streak",
            ],
          },
          "body": "{days} days logged in a row.",
        },
        {
          "id": "i-first-expense",
          "type": "insight_text",
          "lang": "en",
          "tags": {
            "situation": [
              "first_expense",
            ],
          },
          "body": "First {category} entry this month.",
        },
        {
          "id": "i-first-income",
          "type": "insight_text",
          "lang": "en",
          "tags": {
            "situation": [
              "first_income",
            ],
          },
          "body": "First {category} logged this month.",
        },
        {
          "id": "i-no-spend",
          "type": "insight_text",
          "lang": "en",
          "tags": {
            "situation": [
              "no_spend",
            ],
          },
          "body": "{count} no-spend days this month so far.",
        },
        {
          "id": "t-tmpl.balance_all-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.balance_all",
            ],
          },
          "body": "You have {total} across {count} {count|account|accounts}.",
        },
        {
          "id": "t-tmpl.balance_all-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.balance_all",
            ],
          },
          "body": "Aapke {count} {count|account|accounts} mein kul {total} hai.",
        },
        {
          "id": "t-tmpl.balance_all-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.balance_all",
            ],
          },
          "body": "आपके {count} {count|खाते|खातों} में कुल {total} है।",
        },
        {
          "id": "t-tmpl.safe_to_spend_today-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.safe_to_spend_today",
            ],
          },
          "body": "You can still spend {left_today} today.",
        },
        {
          "id": "t-tmpl.safe_to_spend_today-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.safe_to_spend_today",
            ],
          },
          "body": "Aaj aap abhi {left_today} aur kharch kar sakte hain.",
        },
        {
          "id": "t-tmpl.safe_to_spend_today-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.safe_to_spend_today",
            ],
          },
          "body": "आज आप अभी {left_today} और खर्च कर सकते हैं।",
        },
        {
          "id": "t-tmpl.safe_to_spend_today.overspent-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.safe_to_spend_today.overspent",
            ],
          },
          "body": "You've spent {spent_today} today, more than today's {today}.",
        },
        {
          "id": "t-tmpl.safe_to_spend_today.overspent-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.safe_to_spend_today.overspent",
            ],
          },
          "body": "Aaj {spent_today} kharch ho gaya, jo aaj ke {today} se zyada hai.",
        },
        {
          "id": "t-tmpl.safe_to_spend_today.overspent-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.safe_to_spend_today.overspent",
            ],
          },
          "body": "आज {spent_today} खर्च हो गया, जो आज के {today} से ज़्यादा है।",
        },
        {
          "id": "t-tmpl.spend_in_period-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.spend_in_period",
            ],
          },
          "body": "You spent {spent} on {category}.",
        },
        {
          "id": "t-tmpl.spend_in_period-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.spend_in_period",
            ],
          },
          "body": "{category} pe {spent} kharch hua.",
        },
        {
          "id": "t-tmpl.spend_in_period-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.spend_in_period",
            ],
          },
          "body": "{category} पर {spent} खर्च हुआ।",
        },
        {
          "id": "t-tmpl.spend_in_period.all-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.spend_in_period.all",
            ],
          },
          "body": "You spent {spent} in total.",
        },
        {
          "id": "t-tmpl.spend_in_period.all-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.spend_in_period.all",
            ],
          },
          "body": "Kul {spent} kharch hua.",
        },
        {
          "id": "t-tmpl.spend_in_period.all-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.spend_in_period.all",
            ],
          },
          "body": "कुल {spent} खर्च हुआ।",
        },
        {
          "id": "t-tmpl.budget_status_category-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.budget_status_category",
            ],
          },
          "body": "{category}: {left} left of {limit} ({used_pct} used).",
        },
        {
          "id": "t-tmpl.budget_status_category-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.budget_status_category",
            ],
          },
          "body": "{category}: {limit} mein se {left} bacha hai ({used_pct} use hua).",
        },
        {
          "id": "t-tmpl.budget_status_category-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.budget_status_category",
            ],
          },
          "body": "{category}: {limit} में से {left} बचा है ({used_pct} इस्तेमाल हुआ)।",
        },
        {
          "id": "t-tmpl.budget_status_category.over-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.budget_status_category.over",
            ],
          },
          "body": "{category} is {over} over its {limit} limit.",
        },
        {
          "id": "t-tmpl.budget_status_category.over-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.budget_status_category.over",
            ],
          },
          "body": "{category} apni {limit} ki limit se {over} upar hai.",
        },
        {
          "id": "t-tmpl.budget_status_category.over-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.budget_status_category.over",
            ],
          },
          "body": "{category} अपनी {limit} की सीमा से {over} ऊपर है।",
        },
        {
          "id": "t-tmpl.budget_status_category.all-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.budget_status_category.all",
            ],
          },
          "body": "{total_left} left across {count} {count|budget|budgets}; {over_count} over the limit.",
        },
        {
          "id": "t-tmpl.budget_status_category.all-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.budget_status_category.all",
            ],
          },
          "body": "{count} {count|budget|budgets} mein kul {total_left} bacha hai; {over_count} limit se upar.",
        },
        {
          "id": "t-tmpl.budget_status_category.all-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.budget_status_category.all",
            ],
          },
          "body": "{count} बजट में कुल {total_left} बचा है; {over_count} सीमा से ऊपर।",
        },
        {
          "id": "t-tmpl.budget_tight-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.budget_tight",
            ],
          },
          "body": "{count} {count|budget is|budgets are} moving too fast: {names}.",
        },
        {
          "id": "t-tmpl.budget_tight-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.budget_tight",
            ],
          },
          "body": "{count} {count|budget bahut tezi se kharch ho raha hai|budget bahut tezi se kharch ho rahe hain}: {names}.",
        },
        {
          "id": "t-tmpl.budget_tight-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.budget_tight",
            ],
          },
          "body": "{count} बजट बहुत तेज़ी से खर्च {count|हो रहा है|हो रहे हैं}: {names}।",
        },
        {
          "id": "t-tmpl.budget_tight.none-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.budget_tight.none",
            ],
          },
          "body": "No budget is moving too fast right now.",
        },
        {
          "id": "t-tmpl.budget_tight.none-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.budget_tight.none",
            ],
          },
          "body": "Abhi koi budget tezi se kharch nahi ho raha.",
        },
        {
          "id": "t-tmpl.budget_tight.none-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.budget_tight.none",
            ],
          },
          "body": "अभी कोई बजट तेज़ी से खर्च नहीं हो रहा।",
        },
        {
          "id": "t-tmpl.budget_health-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.budget_health",
            ],
          },
          "body": "{elapsed} of the month has gone and your logging streak is {current} {current|day|days}.",
        },
        {
          "id": "t-tmpl.budget_health-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.budget_health",
            ],
          },
          "body": "Mahine ka {elapsed} nikal gaya hai aur aapki logging streak {current} din ki hai.",
        },
        {
          "id": "t-tmpl.budget_health-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.budget_health",
            ],
          },
          "body": "महीने का {elapsed} बीत गया है और आपकी लॉगिंग स्ट्रीक {current} दिन की है।",
        },
        {
          "id": "t-tmpl.where_money_went-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.where_money_went",
            ],
          },
          "body": "Most went to {top_category}: {top_amount} ({top_share} of spending).",
        },
        {
          "id": "t-tmpl.where_money_went-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.where_money_went",
            ],
          },
          "body": "Sabse zyada {top_category} pe gaya: {top_amount} (kharch ka {top_share}).",
        },
        {
          "id": "t-tmpl.where_money_went-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.where_money_went",
            ],
          },
          "body": "सबसे ज़्यादा {top_category} पर गया: {top_amount} (खर्च का {top_share})।",
        },
        {
          "id": "t-tmpl.compare_last_month-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.compare_last_month",
            ],
          },
          "body": "So far this month you've spent {spent_now}; last month it was {spent_before}.",
        },
        {
          "id": "t-tmpl.compare_last_month-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.compare_last_month",
            ],
          },
          "body": "Is mahine ab tak {spent_now} kharch hua; pichle mahine {spent_before} tha.",
        },
        {
          "id": "t-tmpl.compare_last_month-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.compare_last_month",
            ],
          },
          "body": "इस महीने अब तक {spent_now} खर्च हुआ; पिछले महीने {spent_before} था।",
        },
        {
          "id": "t-tmpl.category_trend-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.category_trend",
            ],
          },
          "body": "{category}: {last_month} last month against {previous_average} a month before that.",
        },
        {
          "id": "t-tmpl.category_trend-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.category_trend",
            ],
          },
          "body": "{category}: pichle mahine {last_month}, usse pehle ka average {previous_average}.",
        },
        {
          "id": "t-tmpl.category_trend-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.category_trend",
            ],
          },
          "body": "{category}: पिछले महीने {last_month}, उससे पहले औसतन {previous_average}।",
        },
        {
          "id": "t-tmpl.category_trend.first-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.category_trend.first",
            ],
          },
          "body": "{category}: {this_so_far} so far this month. There is not enough history yet to show a trend.",
        },
        {
          "id": "t-tmpl.category_trend.first-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.category_trend.first",
            ],
          },
          "body": "{category}: is mahine ab tak {this_so_far}. Trend dikhane ke liye abhi itna history nahi hai.",
        },
        {
          "id": "t-tmpl.category_trend.first-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.category_trend.first",
            ],
          },
          "body": "{category}: इस महीने अब तक {this_so_far}। रुझान दिखाने के लिए अभी इतना इतिहास नहीं है।",
        },
        {
          "id": "t-tmpl.category_trend.up-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.category_trend.up",
            ],
          },
          "body": "{category} is going up: {last_month} last month against {previous_average} a month before that.",
        },
        {
          "id": "t-tmpl.category_trend.up-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.category_trend.up",
            ],
          },
          "body": "{category} badh raha hai: pichle mahine {last_month}, usse pehle ka average {previous_average}.",
        },
        {
          "id": "t-tmpl.category_trend.up-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.category_trend.up",
            ],
          },
          "body": "{category} बढ़ रहा है: पिछले महीने {last_month}, उससे पहले औसतन {previous_average}।",
        },
        {
          "id": "t-tmpl.category_trend.down-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.category_trend.down",
            ],
          },
          "body": "{category} is coming down: {last_month} last month against {previous_average} a month before that.",
        },
        {
          "id": "t-tmpl.category_trend.down-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.category_trend.down",
            ],
          },
          "body": "{category} kam ho raha hai: pichle mahine {last_month}, usse pehle ka average {previous_average}.",
        },
        {
          "id": "t-tmpl.category_trend.down-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.category_trend.down",
            ],
          },
          "body": "{category} कम हो रहा है: पिछले महीने {last_month}, उससे पहले औसतन {previous_average}।",
        },
        {
          "id": "t-tmpl.diagnose_spending-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.diagnose_spending",
            ],
          },
          "body": "Here is what your logged spending shows.",
        },
        {
          "id": "t-tmpl.diagnose_spending-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.diagnose_spending",
            ],
          },
          "body": "Aapke logged kharch se yeh dikhta hai.",
        },
        {
          "id": "t-tmpl.diagnose_spending-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.diagnose_spending",
            ],
          },
          "body": "आपके दर्ज खर्च से यह दिखता है।",
        },
        {
          "id": "t-tmpl.overspend_why-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.overspend_why",
            ],
          },
          "body": "{category} is at {used_pct} of its limit with {elapsed} of the month gone.",
        },
        {
          "id": "t-tmpl.overspend_why-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.overspend_why",
            ],
          },
          "body": "{category} apni limit ke {used_pct} pe hai aur mahine ka {elapsed} gaya hai.",
        },
        {
          "id": "t-tmpl.overspend_why-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.overspend_why",
            ],
          },
          "body": "{category} अपनी सीमा के {used_pct} पर है और महीने का {elapsed} बीत गया है।",
        },
        {
          "id": "t-tmpl.biggest_spends-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.biggest_spends",
            ],
          },
          "body": "Your biggest expense was {top_amount} on {top_category} ({top_date}).",
        },
        {
          "id": "t-tmpl.biggest_spends-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.biggest_spends",
            ],
          },
          "body": "Sabse bada kharch {top_category} pe {top_amount} tha ({top_date}).",
        },
        {
          "id": "t-tmpl.biggest_spends-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.biggest_spends",
            ],
          },
          "body": "सबसे बड़ा खर्च {top_category} पर {top_amount} था ({top_date})।",
        },
        {
          "id": "t-tmpl.unusual_spends-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.unusual_spends",
            ],
          },
          "body": "{count} {count|entry looks|entries look} unusual; the biggest is {top_amount} on {top_category}.",
        },
        {
          "id": "t-tmpl.unusual_spends-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.unusual_spends",
            ],
          },
          "body": "{count} {count|entry alag lag rahi hai|entries alag lag rahi hain}; sabse badi {top_category} pe {top_amount}.",
        },
        {
          "id": "t-tmpl.unusual_spends-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.unusual_spends",
            ],
          },
          "body": "{count} एंट्री असामान्य {count|लग रही है|लग रही हैं}; सबसे बड़ी {top_category} पर {top_amount}।",
        },
        {
          "id": "t-tmpl.unusual_spends.none-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.unusual_spends.none",
            ],
          },
          "body": "Nothing looks unusual this month.",
        },
        {
          "id": "t-tmpl.unusual_spends.none-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.unusual_spends.none",
            ],
          },
          "body": "Is mahine kuch alag nahi laga.",
        },
        {
          "id": "t-tmpl.unusual_spends.none-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.unusual_spends.none",
            ],
          },
          "body": "इस महीने कुछ असामान्य नहीं लगा।",
        },
        {
          "id": "t-tmpl.savings_month-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.savings_month",
            ],
          },
          "body": "You've saved {saved} so far this month.",
        },
        {
          "id": "t-tmpl.savings_month-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.savings_month",
            ],
          },
          "body": "Is mahine ab tak {saved} bachaya.",
        },
        {
          "id": "t-tmpl.savings_month-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.savings_month",
            ],
          },
          "body": "इस महीने अब तक {saved} बचाए।",
        },
        {
          "id": "t-tmpl.savings_month.share-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.savings_month.share",
            ],
          },
          "body": "You've saved {saved} so far this month, {saved_pct} of your income.",
        },
        {
          "id": "t-tmpl.savings_month.share-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.savings_month.share",
            ],
          },
          "body": "Is mahine ab tak {saved} bachaya, income ka {saved_pct}.",
        },
        {
          "id": "t-tmpl.savings_month.share-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.savings_month.share",
            ],
          },
          "body": "इस महीने अब तक {saved} बचाए, आमदनी का {saved_pct}।",
        },
        {
          "id": "t-tmpl.savings_month.negative-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.savings_month.negative",
            ],
          },
          "body": "You've spent {saved} more than came in this month.",
        },
        {
          "id": "t-tmpl.savings_month.negative-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.savings_month.negative",
            ],
          },
          "body": "Is mahine aamdani se {saved} zyada kharch hua.",
        },
        {
          "id": "t-tmpl.savings_month.negative-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.savings_month.negative",
            ],
          },
          "body": "इस महीने आमदनी से {saved} ज़्यादा खर्च हुआ।",
        },
        {
          "id": "t-tmpl.savings_trend-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.savings_trend",
            ],
          },
          "body": "Saved this month: {s1.saved}; last month: {s2.saved}.",
        },
        {
          "id": "t-tmpl.savings_trend-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.savings_trend",
            ],
          },
          "body": "Is mahine bachat: {s1.saved}; pichle mahine: {s2.saved}.",
        },
        {
          "id": "t-tmpl.savings_trend-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.savings_trend",
            ],
          },
          "body": "इस महीने बचत: {s1.saved}; पिछले महीने: {s2.saved}।",
        },
        {
          "id": "t-tmpl.daily_average-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.daily_average",
            ],
          },
          "body": "You've spent {average_per_day} a day on average over {days_passed} {days_passed|day|days}.",
        },
        {
          "id": "t-tmpl.daily_average-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.daily_average",
            ],
          },
          "body": "Pichle {days_passed} din mein roz ka average {average_per_day} raha.",
        },
        {
          "id": "t-tmpl.daily_average-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.daily_average",
            ],
          },
          "body": "पिछले {days_passed} दिनों में रोज़ का औसत {average_per_day} रहा।",
        },
        {
          "id": "t-tmpl.days_left_plan-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.days_left_plan",
            ],
          },
          "body": "{left} {left|day|days} left. Your budgets allow {per_day_left} a day ({budget_left} in all).",
        },
        {
          "id": "t-tmpl.days_left_plan-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.days_left_plan",
            ],
          },
          "body": "{left} din {left|bacha hai|bache hain}. Budget ke hisaab se roz {per_day_left} (kul {budget_left}).",
        },
        {
          "id": "t-tmpl.days_left_plan-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.days_left_plan",
            ],
          },
          "body": "{left} दिन {left|बचा है|बचे हैं}। बजट के हिसाब से रोज़ {per_day_left} (कुल {budget_left})।",
        },
        {
          "id": "t-tmpl.days_left_plan.no_budget-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.days_left_plan.no_budget",
            ],
          },
          "body": "{left} {left|day|days} left in this period. Set limits to see a daily amount.",
        },
        {
          "id": "t-tmpl.days_left_plan.no_budget-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.days_left_plan.no_budget",
            ],
          },
          "body": "Is period mein {left} din {left|bacha hai|bache hain}. Roz ka amount dekhne ke liye limit set karein.",
        },
        {
          "id": "t-tmpl.days_left_plan.no_budget-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.days_left_plan.no_budget",
            ],
          },
          "body": "इस अवधि में {left} दिन {left|बचा है|बचे हैं}। रोज़ की रकम देखने के लिए सीमा सेट करें।",
        },
        {
          "id": "t-tmpl.weekday_weekend.weekend_more-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.weekday_weekend.weekend_more",
            ],
          },
          "body": "You spend more at weekends: {weekend_average} a day against {weekday_average} on weekdays.",
        },
        {
          "id": "t-tmpl.weekday_weekend.weekend_more-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.weekday_weekend.weekend_more",
            ],
          },
          "body": "Weekend pe zyada kharch hota hai: roz {weekend_average}, hafte ke din {weekday_average}.",
        },
        {
          "id": "t-tmpl.weekday_weekend.weekend_more-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.weekday_weekend.weekend_more",
            ],
          },
          "body": "वीकेंड पर ज़्यादा खर्च होता है: रोज़ {weekend_average}, बाकी दिन {weekday_average}।",
        },
        {
          "id": "t-tmpl.weekday_weekend.weekday_more-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.weekday_weekend.weekday_more",
            ],
          },
          "body": "You spend more on weekdays: {weekday_average} a day against {weekend_average} at weekends.",
        },
        {
          "id": "t-tmpl.weekday_weekend.weekday_more-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.weekday_weekend.weekday_more",
            ],
          },
          "body": "Hafte ke din zyada kharch hota hai: roz {weekday_average}, weekend pe {weekend_average}.",
        },
        {
          "id": "t-tmpl.weekday_weekend.weekday_more-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.weekday_weekend.weekday_more",
            ],
          },
          "body": "बाकी दिनों में ज़्यादा खर्च होता है: रोज़ {weekday_average}, वीकेंड पर {weekend_average}।",
        },
        {
          "id": "t-tmpl.weekday_weekend.same-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.weekday_weekend.same",
            ],
          },
          "body": "Weekdays and weekends are about the same: {weekday_average} a day.",
        },
        {
          "id": "t-tmpl.weekday_weekend.same-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.weekday_weekend.same",
            ],
          },
          "body": "Weekend aur baaki din lagbhag barabar: roz {weekday_average}.",
        },
        {
          "id": "t-tmpl.weekday_weekend.same-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.weekday_weekend.same",
            ],
          },
          "body": "वीकेंड और बाकी दिन लगभग बराबर: रोज़ {weekday_average}।",
        },
        {
          "id": "t-tmpl.weekday_weekend-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.weekday_weekend",
            ],
          },
          "body": "Weekdays {weekday_average} a day, weekends {weekend_average}.",
        },
        {
          "id": "t-tmpl.weekday_weekend-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.weekday_weekend",
            ],
          },
          "body": "Hafte ke din roz {weekday_average}, weekend pe {weekend_average}.",
        },
        {
          "id": "t-tmpl.weekday_weekend-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.weekday_weekend",
            ],
          },
          "body": "बाकी दिन रोज़ {weekday_average}, वीकेंड पर {weekend_average}।",
        },
        {
          "id": "t-tmpl.by_account-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.by_account",
            ],
          },
          "body": "Most spending went through {top_account}: {top_amount}.",
        },
        {
          "id": "t-tmpl.by_account-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.by_account",
            ],
          },
          "body": "Sabse zyada kharch {top_account} se hua: {top_amount}.",
        },
        {
          "id": "t-tmpl.by_account-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.by_account",
            ],
          },
          "body": "सबसे ज़्यादा खर्च {top_account} से हुआ: {top_amount}।",
        },
        {
          "id": "t-tmpl.spent_on_words-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.spent_on_words",
            ],
          },
          "body": "{total} across {count} {count|entry|entries} matching “{words}”.",
        },
        {
          "id": "t-tmpl.spent_on_words-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.spent_on_words",
            ],
          },
          "body": "“{words}” wali {count} {count|entry|entries} mein kul {total}.",
        },
        {
          "id": "t-tmpl.spent_on_words-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.spent_on_words",
            ],
          },
          "body": "“{words}” वाली {count} एंट्री में कुल {total}।",
        },
        {
          "id": "t-tmpl.spent_on_words.none-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.spent_on_words.none",
            ],
          },
          "body": "Nothing logged matches “{words}”.",
        },
        {
          "id": "t-tmpl.spent_on_words.none-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.spent_on_words.none",
            ],
          },
          "body": "“{words}” se milti koi entry nahi hai.",
        },
        {
          "id": "t-tmpl.spent_on_words.none-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.spent_on_words.none",
            ],
          },
          "body": "“{words}” से मिलती कोई एंट्री नहीं है।",
        },
        {
          "id": "t-tmpl.logging_gaps-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.logging_gaps",
            ],
          },
          "body": "{count} {count|day|days} with nothing logged: {days}.",
        },
        {
          "id": "t-tmpl.logging_gaps-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.logging_gaps",
            ],
          },
          "body": "{count} din kuch log nahi hua: {days}.",
        },
        {
          "id": "t-tmpl.logging_gaps-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.logging_gaps",
            ],
          },
          "body": "{count} दिन कुछ लॉग नहीं हुआ: {days}।",
        },
        {
          "id": "t-tmpl.logging_gaps.none-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.logging_gaps.none",
            ],
          },
          "body": "You've logged every day so far. Nice.",
        },
        {
          "id": "t-tmpl.logging_gaps.none-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.logging_gaps.none",
            ],
          },
          "body": "Ab tak har din log kiya hai. Badhiya.",
        },
        {
          "id": "t-tmpl.logging_gaps.none-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.logging_gaps.none",
            ],
          },
          "body": "अब तक हर दिन लॉग किया है। बढ़िया।",
        },
        {
          "id": "t-tmpl.no_spend_days-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.no_spend_days",
            ],
          },
          "body": "{count} no-spend {count|day|days} this month so far.",
        },
        {
          "id": "t-tmpl.no_spend_days-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.no_spend_days",
            ],
          },
          "body": "Is mahine ab tak {count} no-spend din.",
        },
        {
          "id": "t-tmpl.no_spend_days-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.no_spend_days",
            ],
          },
          "body": "इस महीने अब तक {count} बिना खर्च वाले दिन।",
        },
        {
          "id": "t-tmpl.no_spend_days.none-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.no_spend_days.none",
            ],
          },
          "body": "No no-spend days marked yet this month.",
        },
        {
          "id": "t-tmpl.no_spend_days.none-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.no_spend_days.none",
            ],
          },
          "body": "Is mahine abhi tak koi no-spend din mark nahi hua.",
        },
        {
          "id": "t-tmpl.no_spend_days.none-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.no_spend_days.none",
            ],
          },
          "body": "इस महीने अभी तक कोई बिना खर्च वाला दिन दर्ज नहीं हुआ।",
        },
        {
          "id": "t-tmpl.streak-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.streak",
            ],
          },
          "body": "{current} {current|day|days} logged in a row. Your best is {longest}.",
        },
        {
          "id": "t-tmpl.streak-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.streak",
            ],
          },
          "body": "Lagatar {current} din log kiya. Sabse lambi streak {longest} din.",
        },
        {
          "id": "t-tmpl.streak-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.streak",
            ],
          },
          "body": "लगातार {current} दिन लॉग किया। सबसे लंबी स्ट्रीक {longest} दिन।",
        },
        {
          "id": "t-tmpl.streak.none-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.streak.none",
            ],
          },
          "body": "No streak right now. Log something today to start one.",
        },
        {
          "id": "t-tmpl.streak.none-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.streak.none",
            ],
          },
          "body": "Abhi koi streak nahi hai. Aaj kuch log karke shuru karein.",
        },
        {
          "id": "t-tmpl.streak.none-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.streak.none",
            ],
          },
          "body": "अभी कोई स्ट्रीक नहीं है। आज कुछ लॉग करके शुरू करें।",
        },
        {
          "id": "t-tmpl.review_waiting-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.review_waiting",
            ],
          },
          "body": "{rows} entries are waiting for review, {ready} ready to save.",
        },
        {
          "id": "t-tmpl.review_waiting-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.review_waiting",
            ],
          },
          "body": "{rows} entries review ke liye ruki hain, {ready} save ke liye taiyaar.",
        },
        {
          "id": "t-tmpl.review_waiting-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.review_waiting",
            ],
          },
          "body": "{rows} एंट्री रिव्यू के लिए रुकी हैं, {ready} सेव के लिए तैयार।",
        },
        {
          "id": "t-tmpl.review_waiting.none-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.review_waiting.none",
            ],
          },
          "body": "Nothing is waiting for review.",
        },
        {
          "id": "t-tmpl.review_waiting.none-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.review_waiting.none",
            ],
          },
          "body": "Review ke liye kuch baaki nahi hai.",
        },
        {
          "id": "t-tmpl.review_waiting.none-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.review_waiting.none",
            ],
          },
          "body": "रिव्यू के लिए कुछ बाकी नहीं है।",
        },
        {
          "id": "t-tmpl.what_learned-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.what_learned",
            ],
          },
          "body": "Penny has learned {count} {count|word|words} from your edits.",
        },
        {
          "id": "t-tmpl.what_learned-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.what_learned",
            ],
          },
          "body": "Penny ne aapke badlaavon se {count} shabd {count|seekha hai|seekhe hain}.",
        },
        {
          "id": "t-tmpl.what_learned-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.what_learned",
            ],
          },
          "body": "Penny ने आपके बदलावों से {count} शब्द {count|सीखा है|सीखे हैं}।",
        },
        {
          "id": "t-tmpl.what_learned.none-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.what_learned.none",
            ],
          },
          "body": "Nothing learned yet. Penny learns when you correct a category or account.",
        },
        {
          "id": "t-tmpl.what_learned.none-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.what_learned.none",
            ],
          },
          "body": "Abhi kuch nahi seekha. Category ya account sudharne par Penny seekhti hai.",
        },
        {
          "id": "t-tmpl.what_learned.none-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.what_learned.none",
            ],
          },
          "body": "अभी कुछ नहीं सीखा। कैटेगरी या खाता सुधारने पर Penny सीखती है।",
        },
        {
          "id": "t-tmpl.month_summary-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.month_summary",
            ],
          },
          "body": "Most went to {top_category} ({top_amount}); {elapsed} of the month has gone.",
        },
        {
          "id": "t-tmpl.month_summary-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.month_summary",
            ],
          },
          "body": "Sabse zyada {top_category} pe gaya ({top_amount}); mahine ka {elapsed} nikal gaya.",
        },
        {
          "id": "t-tmpl.month_summary-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.month_summary",
            ],
          },
          "body": "सबसे ज़्यादा {top_category} पर गया ({top_amount}); महीने का {elapsed} बीत गया।",
        },
        {
          "id": "t-tmpl.can_i_spend.within-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.can_i_spend.within",
            ],
          },
          "body": "That fits: you can still spend {left_today} today.",
        },
        {
          "id": "t-tmpl.can_i_spend.within-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.can_i_spend.within",
            ],
          },
          "body": "Ho jaayega: aaj abhi {left_today} aur kharch kar sakte hain.",
        },
        {
          "id": "t-tmpl.can_i_spend.within-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.can_i_spend.within",
            ],
          },
          "body": "हो जाएगा: आज अभी {left_today} और खर्च कर सकते हैं।",
        },
        {
          "id": "t-tmpl.can_i_spend.over-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.can_i_spend.over",
            ],
          },
          "body": "That's more than the {left_today} left for today.",
        },
        {
          "id": "t-tmpl.can_i_spend.over-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.can_i_spend.over",
            ],
          },
          "body": "Yeh aaj ke bache {left_today} se zyada hai.",
        },
        {
          "id": "t-tmpl.can_i_spend.over-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.can_i_spend.over",
            ],
          },
          "body": "यह आज के बचे {left_today} से ज़्यादा है।",
        },
        {
          "id": "t-tmpl.can_i_spend-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.can_i_spend",
            ],
          },
          "body": "Today's safe-to-spend is {left_today}.",
        },
        {
          "id": "t-tmpl.can_i_spend-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.can_i_spend",
            ],
          },
          "body": "Aaj ka safe-to-spend {left_today} hai.",
        },
        {
          "id": "t-tmpl.can_i_spend-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.can_i_spend",
            ],
          },
          "body": "आज का सुरक्षित खर्च {left_today} है।",
        },
        {
          "id": "t-title.balance_all-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "title.balance_all",
            ],
          },
          "body": "Balances",
        },
        {
          "id": "t-title.balance_all-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "title.balance_all",
            ],
          },
          "body": "Balance",
        },
        {
          "id": "t-title.balance_all-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "title.balance_all",
            ],
          },
          "body": "बैलेंस",
        },
        {
          "id": "t-title.safe_to_spend_today-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "title.safe_to_spend_today",
            ],
          },
          "body": "Safe to spend today",
        },
        {
          "id": "t-title.safe_to_spend_today-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "title.safe_to_spend_today",
            ],
          },
          "body": "Aaj ka safe-to-spend",
        },
        {
          "id": "t-title.safe_to_spend_today-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "title.safe_to_spend_today",
            ],
          },
          "body": "आज का सुरक्षित खर्च",
        },
        {
          "id": "t-title.spend_in_period-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "title.spend_in_period",
            ],
          },
          "body": "Spent",
        },
        {
          "id": "t-title.spend_in_period-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "title.spend_in_period",
            ],
          },
          "body": "Kharch",
        },
        {
          "id": "t-title.spend_in_period-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "title.spend_in_period",
            ],
          },
          "body": "खर्च",
        },
        {
          "id": "t-title.budget_status_category-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "title.budget_status_category",
            ],
          },
          "body": "Budget used",
        },
        {
          "id": "t-title.budget_status_category-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "title.budget_status_category",
            ],
          },
          "body": "Budget use",
        },
        {
          "id": "t-title.budget_status_category-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "title.budget_status_category",
            ],
          },
          "body": "बजट इस्तेमाल",
        },
        {
          "id": "t-title.budget_tight-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "title.budget_tight",
            ],
          },
          "body": "Over pace",
        },
        {
          "id": "t-title.budget_tight-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "title.budget_tight",
            ],
          },
          "body": "Tez kharch",
        },
        {
          "id": "t-title.budget_tight-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "title.budget_tight",
            ],
          },
          "body": "तेज़ खर्च",
        },
        {
          "id": "t-title.budget_health-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "title.budget_health",
            ],
          },
          "body": "Budgets this month",
        },
        {
          "id": "t-title.budget_health-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "title.budget_health",
            ],
          },
          "body": "Is mahine ke budget",
        },
        {
          "id": "t-title.budget_health-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "title.budget_health",
            ],
          },
          "body": "इस महीने के बजट",
        },
        {
          "id": "t-title.where_money_went-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "title.where_money_went",
            ],
          },
          "body": "Where it went",
        },
        {
          "id": "t-title.where_money_went-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "title.where_money_went",
            ],
          },
          "body": "Paisa kahan gaya",
        },
        {
          "id": "t-title.where_money_went-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "title.where_money_went",
            ],
          },
          "body": "पैसा कहाँ गया",
        },
        {
          "id": "t-title.compare_last_month-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "title.compare_last_month",
            ],
          },
          "body": "Last month and this month",
        },
        {
          "id": "t-title.compare_last_month-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "title.compare_last_month",
            ],
          },
          "body": "Pichla aur yeh mahina",
        },
        {
          "id": "t-title.compare_last_month-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "title.compare_last_month",
            ],
          },
          "body": "पिछला और यह महीना",
        },
        {
          "id": "t-title.category_trend-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "title.category_trend",
            ],
          },
          "body": "Month by month",
        },
        {
          "id": "t-title.category_trend-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "title.category_trend",
            ],
          },
          "body": "Mahine dar mahine",
        },
        {
          "id": "t-title.category_trend-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "title.category_trend",
            ],
          },
          "body": "महीने दर महीने",
        },
        {
          "id": "t-title.overspend_why-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "title.overspend_why",
            ],
          },
          "body": "Biggest entries",
        },
        {
          "id": "t-title.overspend_why-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "title.overspend_why",
            ],
          },
          "body": "Sabse bade kharche",
        },
        {
          "id": "t-title.overspend_why-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "title.overspend_why",
            ],
          },
          "body": "सबसे बड़े खर्चे",
        },
        {
          "id": "t-title.biggest_spends-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "title.biggest_spends",
            ],
          },
          "body": "Biggest expenses",
        },
        {
          "id": "t-title.biggest_spends-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "title.biggest_spends",
            ],
          },
          "body": "Sabse bade kharche",
        },
        {
          "id": "t-title.biggest_spends-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "title.biggest_spends",
            ],
          },
          "body": "सबसे बड़े खर्चे",
        },
        {
          "id": "t-title.unusual_spends-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "title.unusual_spends",
            ],
          },
          "body": "Unusual entries",
        },
        {
          "id": "t-title.unusual_spends-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "title.unusual_spends",
            ],
          },
          "body": "Alag entries",
        },
        {
          "id": "t-title.unusual_spends-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "title.unusual_spends",
            ],
          },
          "body": "असामान्य एंट्री",
        },
        {
          "id": "t-title.savings_month-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "title.savings_month",
            ],
          },
          "body": "Saved",
        },
        {
          "id": "t-title.savings_month-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "title.savings_month",
            ],
          },
          "body": "Bachat",
        },
        {
          "id": "t-title.savings_month-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "title.savings_month",
            ],
          },
          "body": "बचत",
        },
        {
          "id": "t-title.savings_trend-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "title.savings_trend",
            ],
          },
          "body": "Saving by month",
        },
        {
          "id": "t-title.savings_trend-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "title.savings_trend",
            ],
          },
          "body": "Mahine ki bachat",
        },
        {
          "id": "t-title.savings_trend-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "title.savings_trend",
            ],
          },
          "body": "महीने की बचत",
        },
        {
          "id": "t-title.daily_average-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "title.daily_average",
            ],
          },
          "body": "Spent per day",
        },
        {
          "id": "t-title.daily_average-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "title.daily_average",
            ],
          },
          "body": "Roz ka kharch",
        },
        {
          "id": "t-title.daily_average-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "title.daily_average",
            ],
          },
          "body": "रोज़ का खर्च",
        },
        {
          "id": "t-title.days_left_plan-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "title.days_left_plan",
            ],
          },
          "body": "Per day left",
        },
        {
          "id": "t-title.days_left_plan-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "title.days_left_plan",
            ],
          },
          "body": "Roz ke liye bacha",
        },
        {
          "id": "t-title.days_left_plan-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "title.days_left_plan",
            ],
          },
          "body": "रोज़ के लिए बचा",
        },
        {
          "id": "t-title.weekday_weekend-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "title.weekday_weekend",
            ],
          },
          "body": "Weekdays and weekends",
        },
        {
          "id": "t-title.weekday_weekend-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "title.weekday_weekend",
            ],
          },
          "body": "Hafte ke din aur weekend",
        },
        {
          "id": "t-title.weekday_weekend-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "title.weekday_weekend",
            ],
          },
          "body": "बाकी दिन और वीकेंड",
        },
        {
          "id": "t-title.by_account-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "title.by_account",
            ],
          },
          "body": "By account",
        },
        {
          "id": "t-title.by_account-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "title.by_account",
            ],
          },
          "body": "Account ke hisaab se",
        },
        {
          "id": "t-title.by_account-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "title.by_account",
            ],
          },
          "body": "खाते के हिसाब से",
        },
        {
          "id": "t-title.spent_on_words-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "title.spent_on_words",
            ],
          },
          "body": "Matching entries",
        },
        {
          "id": "t-title.spent_on_words-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "title.spent_on_words",
            ],
          },
          "body": "Milti entries",
        },
        {
          "id": "t-title.spent_on_words-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "title.spent_on_words",
            ],
          },
          "body": "मिलती एंट्री",
        },
        {
          "id": "t-title.logging_gaps-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "title.logging_gaps",
            ],
          },
          "body": "Days not logged",
        },
        {
          "id": "t-title.logging_gaps-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "title.logging_gaps",
            ],
          },
          "body": "Bina log ke din",
        },
        {
          "id": "t-title.logging_gaps-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "title.logging_gaps",
            ],
          },
          "body": "बिना लॉग के दिन",
        },
        {
          "id": "t-title.no_spend_days-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "title.no_spend_days",
            ],
          },
          "body": "No-spend days",
        },
        {
          "id": "t-title.no_spend_days-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "title.no_spend_days",
            ],
          },
          "body": "No-spend din",
        },
        {
          "id": "t-title.no_spend_days-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "title.no_spend_days",
            ],
          },
          "body": "बिना खर्च वाले दिन",
        },
        {
          "id": "t-title.streak-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "title.streak",
            ],
          },
          "body": "Streak",
        },
        {
          "id": "t-title.streak-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "title.streak",
            ],
          },
          "body": "Streak",
        },
        {
          "id": "t-title.streak-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "title.streak",
            ],
          },
          "body": "स्ट्रीक",
        },
        {
          "id": "t-title.what_learned-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "title.what_learned",
            ],
          },
          "body": "Things Penny learned",
        },
        {
          "id": "t-title.what_learned-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "title.what_learned",
            ],
          },
          "body": "Penny ne kya seekha",
        },
        {
          "id": "t-title.what_learned-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "title.what_learned",
            ],
          },
          "body": "Penny ने क्या सीखा",
        },
        {
          "id": "t-title.month_summary-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "title.month_summary",
            ],
          },
          "body": "Where it went",
        },
        {
          "id": "t-title.month_summary-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "title.month_summary",
            ],
          },
          "body": "Paisa kahan gaya",
        },
        {
          "id": "t-title.month_summary-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "title.month_summary",
            ],
          },
          "body": "पैसा कहाँ गया",
        },
        {
          "id": "t-ask.ASK_PAID_AMOUNT-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "ask.ASK_PAID_AMOUNT",
            ],
          },
          "body": "How much did you pay for {item}?",
        },
        {
          "id": "t-ask.ASK_PAID_AMOUNT-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "ask.ASK_PAID_AMOUNT",
            ],
          },
          "body": "{item} ke liye kitna diya?",
        },
        {
          "id": "t-ask.ASK_PAID_AMOUNT-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "ask.ASK_PAID_AMOUNT",
            ],
          },
          "body": "{item} के लिए कितना दिया?",
        },
        {
          "id": "t-ask.ASK_WHICH_AMOUNT-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "ask.ASK_WHICH_AMOUNT",
            ],
          },
          "body": "Was {item} {a} or {b}?",
        },
        {
          "id": "t-ask.ASK_WHICH_AMOUNT-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "ask.ASK_WHICH_AMOUNT",
            ],
          },
          "body": "{item} {a} tha ya {b}?",
        },
        {
          "id": "t-ask.ASK_WHICH_AMOUNT-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "ask.ASK_WHICH_AMOUNT",
            ],
          },
          "body": "{item} {a} था या {b}?",
        },
        {
          "id": "t-ask.ASK_MISSING_AMOUNT-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "ask.ASK_MISSING_AMOUNT",
            ],
          },
          "body": "How much did you spend on {item}?",
        },
        {
          "id": "t-ask.ASK_MISSING_AMOUNT-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "ask.ASK_MISSING_AMOUNT",
            ],
          },
          "body": "{item} pe kitna kharch hua?",
        },
        {
          "id": "t-ask.ASK_MISSING_AMOUNT-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "ask.ASK_MISSING_AMOUNT",
            ],
          },
          "body": "{item} पर कितना खर्च हुआ?",
        },
        {
          "id": "t-ask.ASK_DIRECTION-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "ask.ASK_DIRECTION",
            ],
          },
          "body": "Did you pay for {item}?",
        },
        {
          "id": "t-ask.ASK_DIRECTION-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "ask.ASK_DIRECTION",
            ],
          },
          "body": "{item} ke paise aapne diye?",
        },
        {
          "id": "t-ask.ASK_DIRECTION-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "ask.ASK_DIRECTION",
            ],
          },
          "body": "{item} के पैसे आपने दिए?",
        },
        {
          "id": "t-ask.ASK_DID_PAY-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "ask.ASK_DID_PAY",
            ],
          },
          "body": "Have you already paid for {item}?",
        },
        {
          "id": "t-ask.ASK_DID_PAY-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "ask.ASK_DID_PAY",
            ],
          },
          "body": "{item} ke paise de diye kya?",
        },
        {
          "id": "t-ask.ASK_DID_PAY-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "ask.ASK_DID_PAY",
            ],
          },
          "body": "क्या {item} के पैसे दे दिए?",
        },
        {
          "id": "t-ask.ASK_UNIT_OR_TOTAL-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "ask.ASK_UNIT_OR_TOTAL",
            ],
          },
          "body": "Was {price} for each {item} or the total?",
        },
        {
          "id": "t-ask.ASK_UNIT_OR_TOTAL-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "ask.ASK_UNIT_OR_TOTAL",
            ],
          },
          "body": "{price} ek {item} ka tha ya total?",
        },
        {
          "id": "t-ask.ASK_UNIT_OR_TOTAL-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "ask.ASK_UNIT_OR_TOTAL",
            ],
          },
          "body": "{price} एक {item} का था या कुल?",
        },
        {
          "id": "t-ask.ASK_WHICH_ENTRY-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "ask.ASK_WHICH_ENTRY",
            ],
          },
          "body": "Which one?",
        },
        {
          "id": "t-ask.ASK_WHICH_ENTRY-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "ask.ASK_WHICH_ENTRY",
            ],
          },
          "body": "Kaunsa wala?",
        },
        {
          "id": "t-ask.ASK_WHICH_ENTRY-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "ask.ASK_WHICH_ENTRY",
            ],
          },
          "body": "कौन सा?",
        },
        {
          "id": "t-chip.paid-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "chip.paid",
            ],
          },
          "body": "Paid {a}",
        },
        {
          "id": "t-chip.paid-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "chip.paid",
            ],
          },
          "body": "{a} diye",
        },
        {
          "id": "t-chip.paid-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "chip.paid",
            ],
          },
          "body": "{a} दिए",
        },
        {
          "id": "t-chip.paid_different-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "chip.paid_different",
            ],
          },
          "body": "Paid a different amount",
        },
        {
          "id": "t-chip.paid_different-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "chip.paid_different",
            ],
          },
          "body": "Alag amount diya",
        },
        {
          "id": "t-chip.paid_different-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "chip.paid_different",
            ],
          },
          "body": "अलग रकम दी",
        },
        {
          "id": "t-chip.not_paid-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "chip.not_paid",
            ],
          },
          "body": "Didn't pay",
        },
        {
          "id": "t-chip.not_paid-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "chip.not_paid",
            ],
          },
          "body": "Nahi diya",
        },
        {
          "id": "t-chip.not_paid-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "chip.not_paid",
            ],
          },
          "body": "नहीं दिया",
        },
        {
          "id": "t-chip.savings-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "chip.savings",
            ],
          },
          "body": "How much did I save?",
        },
        {
          "id": "t-chip.savings-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "chip.savings",
            ],
          },
          "body": "Kitna bachaya?",
        },
        {
          "id": "t-chip.savings-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "chip.savings",
            ],
          },
          "body": "कितना बचाया?",
        },
        {
          "id": "t-refuse.advice-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "refuse.advice",
            ],
          },
          "body": "I can't recommend investments. I can show how much you invest each month or what you can set aside.",
        },
        {
          "id": "t-refuse.advice-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "refuse.advice",
            ],
          },
          "body":
            "Investment ki salah yahan nahi milti. Har mahine kitna invest hota hai ya kitna bachaya ja sakta hai, woh dekh sakte hain.",
        },
        {
          "id": "t-refuse.advice-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "refuse.advice",
            ],
          },
          "body": "यहाँ निवेश की सलाह नहीं मिलती। हर महीने कितना निवेश होता है या कितना बचाया जा सकता है, वह देख सकते हैं।",
        },
        {
          "id": "t-refuse.move_money-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "refuse.move_money",
            ],
          },
          "body": "I can't move money. Want me to log it once you've paid?",
        },
        {
          "id": "t-refuse.move_money-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "refuse.move_money",
            ],
          },
          "body": "Yahan se paise nahi bheje ja sakte. Pay karne ke baad log kar dein?",
        },
        {
          "id": "t-refuse.move_money-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "refuse.move_money",
            ],
          },
          "body": "यहाँ से पैसे नहीं भेजे जा सकते। भुगतान के बाद इसे लॉग कर दें?",
        },
        {
          "id": "t-refuse.non_money-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "refuse.non_money",
            ],
          },
          "body": "I'm here for your money in Penny Pulse. Try 'where did my money go this month'.",
        },
        {
          "id": "t-refuse.non_money-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "refuse.non_money",
            ],
          },
          "body": "Penny Pulse mein sirf aapke paison ki baat hoti hai. Try karein: 'is mahine paisa kahan gaya'.",
        },
        {
          "id": "t-refuse.non_money-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "refuse.non_money",
            ],
          },
          "body": "Penny Pulse में सिर्फ़ आपके पैसों की बात होती है। आज़माएँ: 'इस महीने पैसा कहाँ गया'।",
        },
        {
          "id": "t-refuse.other_person-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "refuse.other_person",
            ],
          },
          "body": "I only know what's logged on this phone.",
        },
        {
          "id": "t-refuse.other_person-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "refuse.other_person",
            ],
          },
          "body": "Sirf is phone pe log ki gayi entries ki jaankari hai.",
        },
        {
          "id": "t-refuse.other_person-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "refuse.other_person",
            ],
          },
          "body": "सिर्फ़ इस फ़ोन पर लॉग की गई एंट्री की जानकारी है।",
        },
        {
          "id": "t-reply.chitchat-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "reply.chitchat",
            ],
          },
          "body": "Hi! Tell me what you spent, or ask about your money.",
        },
        {
          "id": "t-reply.chitchat-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "reply.chitchat",
            ],
          },
          "body": "Hi! Batayein kya kharch kiya, ya paison ke baare mein poochhein.",
        },
        {
          "id": "t-reply.chitchat-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "reply.chitchat",
            ],
          },
          "body": "नमस्ते! बताइए क्या खर्च किया, या पैसों के बारे में पूछिए।",
        },
        {
          "id": "t-reply.not_a_log-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "reply.not_a_log",
            ],
          },
          "body": "Okay, nothing to log.",
        },
        {
          "id": "t-reply.not_a_log-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "reply.not_a_log",
            ],
          },
          "body": "Theek hai, kuch log nahi kiya.",
        },
        {
          "id": "t-reply.not_a_log-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "reply.not_a_log",
            ],
          },
          "body": "ठीक है, कुछ लॉग नहीं किया।",
        },
        {
          "id": "t-reply.unclear-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "reply.unclear",
            ],
          },
          "body": "I didn't get that. Try 'auto 250' or ask a question.",
        },
        {
          "id": "t-reply.unclear-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "reply.unclear",
            ],
          },
          "body": "Samajh nahi aaya. 'auto 250' likh kar dekhein ya koi sawaal poochhein.",
        },
        {
          "id": "t-reply.unclear-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "reply.unclear",
            ],
          },
          "body": "समझ नहीं आया। 'auto 250' लिखकर देखें या कोई सवाल पूछें।",
        },
        {
          "id": "t-reply.cant_answer_yet-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "reply.cant_answer_yet",
            ],
          },
          "body": "I can't answer that yet.",
        },
        {
          "id": "t-reply.cant_answer_yet-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "reply.cant_answer_yet",
            ],
          },
          "body": "Iska jawab abhi nahi mil sakta.",
        },
        {
          "id": "t-reply.cant_answer_yet-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "reply.cant_answer_yet",
            ],
          },
          "body": "इसका जवाब अभी नहीं मिल सकता।",
        },
        {
          "id": "t-reply.not_yet-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "reply.not_yet",
            ],
          },
          "body": "I can't do that from chat yet.",
        },
        {
          "id": "t-reply.not_yet-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "reply.not_yet",
            ],
          },
          "body": "Yeh abhi chat se nahi hota.",
        },
        {
          "id": "t-reply.not_yet-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "reply.not_yet",
            ],
          },
          "body": "यह अभी चैट से नहीं होता।",
        },
        {
          "id": "t-reply.unlock-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "reply.unlock",
            ],
          },
          "body": "Unlock to see that.",
        },
        {
          "id": "t-reply.unlock-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "reply.unlock",
            ],
          },
          "body": "Dekhne ke liye unlock karein.",
        },
        {
          "id": "t-reply.unlock-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "reply.unlock",
            ],
          },
          "body": "देखने के लिए अनलॉक करें।",
        },
        {
          "id": "t-reply.no_data-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "reply.no_data",
            ],
          },
          "body": "No entries for that period yet.",
        },
        {
          "id": "t-reply.no_data-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "reply.no_data",
            ],
          },
          "body": "Us period mein abhi koi entry nahi hai.",
        },
        {
          "id": "t-reply.no_data-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "reply.no_data",
            ],
          },
          "body": "उस अवधि में अभी कोई एंट्री नहीं है।",
        },
        {
          "id": "t-reply.no_budget-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "reply.no_budget",
            ],
          },
          "body": "There's no budget for that yet. Set limits on the Budget page.",
        },
        {
          "id": "t-reply.no_budget-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "reply.no_budget",
            ],
          },
          "body": "Iske liye abhi koi budget nahi hai. Budget page pe limit set karein.",
        },
        {
          "id": "t-reply.no_budget-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "reply.no_budget",
            ],
          },
          "body": "इसके लिए अभी कोई बजट नहीं है। बजट पेज पर लिमिट सेट करें।",
        },
        {
          "id": "t-reply.step_failed-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "reply.step_failed",
            ],
          },
          "body": "I couldn't work that out just now. Please try again.",
        },
        {
          "id": "t-reply.step_failed-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "reply.step_failed",
            ],
          },
          "body": "Abhi iska hisaab nahi ho paaya. Dobara try karein.",
        },
        {
          "id": "t-reply.step_failed-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "reply.step_failed",
            ],
          },
          "body": "अभी इसका हिसाब नहीं हो पाया। फिर से कोशिश करें।",
        },
        {
          "id": "t-reply.explain_unavailable-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "reply.explain_unavailable",
            ],
          },
          "body": "Here are the numbers. Penny's explanation needs Penny cloud.",
        },
        {
          "id": "t-reply.explain_unavailable-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "reply.explain_unavailable",
            ],
          },
          "body": "Yeh rahe numbers. Penny ki explanation ke liye Penny cloud chahiye.",
        },
        {
          "id": "t-reply.explain_unavailable-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "reply.explain_unavailable",
            ],
          },
          "body": "ये रहे आंकड़े। Penny की व्याख्या के लिए Penny cloud चाहिए।",
        },
        {
          "id": "t-reply.no_advice-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "reply.no_advice",
            ],
          },
          "body": "Penny explains your numbers; it doesn't recommend investments.",
        },
        {
          "id": "t-reply.no_advice-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "reply.no_advice",
            ],
          },
          "body": "Yahan sirf aapke numbers samjhaaye jaate hain; investment ki salah nahi di jaati.",
        },
        {
          "id": "t-reply.no_advice-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "reply.no_advice",
            ],
          },
          "body": "यहाँ सिर्फ़ आपके आंकड़े समझाए जाते हैं; निवेश की सलाह नहीं दी जाती।",
        },
        {
          "id": "t-suggest.1-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "suggest.1",
            ],
          },
          "body": "Where did my money go this month?",
        },
        {
          "id": "t-suggest.1-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "suggest.1",
            ],
          },
          "body": "Is mahine paisa kahan gaya?",
        },
        {
          "id": "t-suggest.1-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "suggest.1",
            ],
          },
          "body": "इस महीने पैसा कहाँ गया?",
        },
        {
          "id": "t-suggest.2-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "suggest.2",
            ],
          },
          "body": "How much can I spend today?",
        },
        {
          "id": "t-suggest.2-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "suggest.2",
            ],
          },
          "body": "Aaj kitna kharch kar sakte hain?",
        },
        {
          "id": "t-suggest.2-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "suggest.2",
            ],
          },
          "body": "आज कितना खर्च कर सकते हैं?",
        },
        {
          "id": "t-suggest.3-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "suggest.3",
            ],
          },
          "body": "How much is left in my food budget?",
        },
        {
          "id": "t-suggest.3-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "suggest.3",
            ],
          },
          "body": "Food budget kitna bacha?",
        },
        {
          "id": "t-suggest.3-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "suggest.3",
            ],
          },
          "body": "खाने का बजट कितना बचा?",
        },
        {
          "id": "t-note.not_paid-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "note.not_paid",
            ],
          },
          "body": "Not logged: {item} (not paid).",
        },
        {
          "id": "t-note.not_paid-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "note.not_paid",
            ],
          },
          "body": "Log nahi kiya: {item} (paise nahi diye).",
        },
        {
          "id": "t-note.not_paid-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "note.not_paid",
            ],
          },
          "body": "लॉग नहीं किया: {item} (पैसे नहीं दिए)।",
        },
        {
          "id": "t-note.waiting-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "note.waiting",
            ],
          },
          "body": "This doesn't include {n|the entry|the # entries} waiting to be saved.",
        },
        {
          "id": "t-note.waiting-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "note.waiting",
            ],
          },
          "body": "Ismein save hone wali {n} {n|entry shaamil nahi hai|entries shaamil nahi hain}.",
        },
        {
          "id": "t-note.waiting-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "note.waiting",
            ],
          },
          "body": "इसमें सेव होने वाली {n} एंट्री शामिल नहीं {n|है|हैं}।",
        },
      ],
    },
    "workflows": [
      {
        "id": "balance_all",
        "version": 1,
        "minAppVersion": "0.3.0",
        "featureKey": "reads_basic",
        "examples": [
          "what's my balance",
          "how much money do I have",
          "kitna paisa hai",
          "balance kitna hai",
          "मेरे पास कितना पैसा है",
          "बैलेंस कितना है",
        ],
        "slots": [],
        "steps": [
          {
            "action": "list_accounts",
            "args": {},
          },
        ],
        "explain": {
          "template": "tmpl.balance_all",
        },
        "visual": {
          "kind": "TABLE",
          "title": "title.balance_all",
          "unit": "INR",
          "seriesFrom": [
            "accounts",
          ],
        },
      },
      {
        "id": "safe_to_spend_today",
        "version": 1,
        "minAppVersion": "0.3.0",
        "featureKey": "reads_basic",
        "examples": [
          "how much can I spend today",
          "safe to spend today",
          "aaj kitna kharch kar sakta hoon",
          "aaj kitna kharch kar sakti hoon",
          "आज कितना खर्च कर सकते हैं",
        ],
        "slots": [],
        "steps": [
          {
            "action": "safe_to_spend",
            "args": {},
          },
        ],
        "explain": {
          "template": "tmpl.safe_to_spend_today",
        },
        "visual": {
          "kind": "STAT",
          "title": "title.safe_to_spend_today",
          "unit": "INR",
          "seriesFrom": [
            "stat",
          ],
        },
      },
      {
        "id": "spend_in_period",
        "version": 1,
        "minAppVersion": "0.3.0",
        "featureKey": "reads_basic",
        "examples": [
          "how much on food this week",
          "how much did I spend this month",
          "how much did I spend on travel last month",
          "is mahine food pe kitna gaya",
          "kitna kharch hua",
          "इस महीने खाने पर कितना खर्च हुआ",
          "कितना खर्च हुआ",
        ],
        "slots": [
          {
            "name": "period",
            "type": "Period",
            "default": "this",
          },
          {
            "name": "category",
            "type": "Category",
            "default": "",
          },
        ],
        "steps": [
          {
            "action": "get_spending",
            "args": {
              "period": "$period",
              "category": "$category",
            },
          },
        ],
        "explain": {
          "template": "tmpl.spend_in_period",
        },
        "visual": {
          "kind": "STAT",
          "title": "title.spend_in_period",
          "unit": "INR",
          "seriesFrom": [
            "spent",
          ],
        },
      },
      {
        "id": "budget_status_category",
        "version": 1,
        "minAppVersion": "0.3.0",
        "featureKey": "reads_basic",
        "examples": [
          "how much is left in my food budget",
          "food budget left",
          "food budget kitna bacha",
          "budget kitna bacha hai",
          "खाने का बजट कितना बचा",
          "बजट कितना बचा है",
        ],
        "slots": [
          {
            "name": "category",
            "type": "Category",
            "default": "",
          },
        ],
        "steps": [
          {
            "action": "get_budget_status",
            "args": {
              "period": "this",
              "category": "$category",
            },
          },
        ],
        "explain": {
          "template": "tmpl.budget_status_category",
        },
        "visual": {
          "kind": "PROGRESS",
          "title": "title.budget_status_category",
          "unit": "PERCENT",
          "seriesFrom": [
            "progress",
          ],
        },
      },
      {
        "id": "budget_tight",
        "version": 1,
        "minAppVersion": "0.3.0",
        "featureKey": "workflows",
        "examples": [
          "which budgets are tight",
          "which budgets are over pace",
          "kaunse budget tight hain",
          "kis budget pe zyada kharch ho raha hai",
          "कौन से बजट तंग हैं",
        ],
        "slots": [],
        "steps": [
          {
            "action": "budget_pace",
            "args": {
              "period": "this",
              "only": "over_pace",
            },
          },
        ],
        "explain": {
          "template": "tmpl.budget_tight",
        },
        "visual": {
          "kind": "PROGRESS",
          "title": "title.budget_tight",
          "unit": "PERCENT",
          "seriesFrom": [
            "progress",
          ],
        },
      },
      {
        "id": "budget_health",
        "version": 1,
        "minAppVersion": "0.3.0",
        "featureKey": "workflows",
        "examples": [
          "how am I doing this month",
          "how is my budget doing",
          "is mahine kaisa chal raha hai",
          "budget kaisa chal raha hai",
          "इस महीने कैसा चल रहा है",
        ],
        "slots": [],
        "steps": [
          {
            "action": "budget_pace",
            "args": {
              "period": "this",
            },
          },
          {
            "action": "savings_this_month",
            "args": {
              "period": "this",
            },
          },
          {
            "action": "streak_status",
            "args": {},
          },
        ],
        "explain": {
          "instruction":
            "Say how this month is going against the budgets: which categories are over pace, how saving is going (use the share of income; the amount is private), and the logging streak. Encouraging and practical.",
          "template": "tmpl.budget_health",
        },
        "visual": {
          "kind": "PROGRESS",
          "title": "title.budget_health",
          "unit": "PERCENT",
          "seriesFrom": [
            "s1.progress",
          ],
        },
      },
      {
        "id": "where_money_went",
        "version": 1,
        "minAppVersion": "0.3.0",
        "featureKey": "workflows",
        "examples": [
          "where did my money go this month",
          "what did I spend the most on",
          "paisa kahan gaya",
          "sabse zyada kharch kis pe hua",
          "पैसा कहाँ गया",
          "सबसे ज़्यादा खर्च किस पर हुआ",
        ],
        "slots": [
          {
            "name": "period",
            "type": "Period",
            "default": "this",
          },
        ],
        "steps": [
          {
            "action": "top_categories",
            "args": {
              "period": "$period",
              "count": "6",
            },
          },
        ],
        "explain": {
          "template": "tmpl.where_money_went",
        },
        "visual": {
          "kind": "DONUT",
          "title": "title.where_money_went",
          "unit": "INR",
          "seriesFrom": [
            "categories",
          ],
        },
      },
      {
        "id": "compare_last_month",
        "version": 1,
        "minAppVersion": "0.3.0",
        "featureKey": "workflows",
        "examples": [
          "did I spend more than last month",
          "compare with last month",
          "compare food with last month",
          "pichle mahine se zyada kharch hua kya",
          "pichle mahine se compare karo",
          "पिछले महीने से ज़्यादा खर्च हुआ क्या",
        ],
        "slots": [
          {
            "name": "category",
            "type": "Category",
            "default": "",
          },
        ],
        "steps": [
          {
            "action": "compare_months",
            "args": {
              "periodA": "last",
              "periodB": "this",
              "category": "$category",
            },
          },
        ],
        "explain": {
          "instruction":
            "Compare spending so far this month with last month. This month is not over yet, so say so if this month is lower; do not predict.",
          "template": "tmpl.compare_last_month",
        },
        "visual": {
          "kind": "VBAR",
          "title": "title.compare_last_month",
          "unit": "INR",
          "seriesFrom": [
            "months",
          ],
        },
      },
      {
        "id": "category_trend",
        "version": 1,
        "minAppVersion": "0.3.0",
        "featureKey": "workflows",
        "examples": [
          "is my food spending going up",
          "how has my travel spending changed",
          "food ka kharch badh raha hai kya",
          "kharch badh raha hai kya",
          "क्या खाने का खर्च बढ़ रहा है",
        ],
        "slots": [
          {
            "name": "category",
            "type": "Category",
            "default": "",
          },
        ],
        "steps": [
          {
            "action": "category_trend",
            "args": {
              "category": "$category",
              "months": "6",
            },
          },
        ],
        "explain": {
          "instruction":
            'Describe how spending on this category has moved over these months, using the trend given. The trend compares the last complete month with the months before it. The final point is this month so far and is not complete: mention it as "so far", never as a rise or a fall.',
          "template": "tmpl.category_trend",
        },
        "visual": {
          "kind": "LINE",
          "title": "title.category_trend",
          "unit": "INR",
          "seriesFrom": [
            "trend",
          ],
        },
      },
      {
        "id": "overspend_why",
        "version": 1,
        "minAppVersion": "0.3.0",
        "featureKey": "workflows",
        "examples": [
          "why did I overspend on food",
          "why is my budget tight this month",
          "food pe itna zyada kyun gaya",
          "budget kyun tight hai",
          "खाने पर इतना ज़्यादा क्यों गया",
        ],
        "slots": [
          {
            "name": "category",
            "type": "Category",
            "default": "",
          },
        ],
        "steps": [
          {
            "action": "budget_pace",
            "args": {
              "period": "this",
              "category": "$category",
            },
          },
          {
            "action": "biggest_entries",
            "args": {
              "period": "this",
              "category": "$category",
              "count": "3",
            },
          },
          {
            "action": "compare_months",
            "args": {
              "periodA": "last",
              "periodB": "this",
              "category": "$category",
            },
          },
        ],
        "explain": {
          "instruction":
            "Explain why this category is ahead of its budget using its pace, its biggest entries and last month. Practical, no lecturing.",
          "template": "tmpl.overspend_why",
        },
        "visual": {
          "kind": "HBAR",
          "title": "title.overspend_why",
          "unit": "INR",
          "seriesFrom": [
            "s2.entries",
          ],
        },
      },
      {
        "id": "biggest_spends",
        "version": 1,
        "minAppVersion": "0.3.0",
        "featureKey": "workflows",
        "examples": [
          "my biggest expenses this month",
          "what were my biggest spends",
          "sabse bade kharche",
          "sabse bada kharch kaunsa tha",
          "सबसे बड़े खर्चे",
        ],
        "slots": [
          {
            "name": "period",
            "type": "Period",
            "default": "this",
          },
        ],
        "steps": [
          {
            "action": "biggest_entries",
            "args": {
              "period": "$period",
              "count": "5",
            },
          },
        ],
        "explain": {
          "template": "tmpl.biggest_spends",
        },
        "visual": {
          "kind": "TABLE",
          "title": "title.biggest_spends",
          "unit": "INR",
          "seriesFrom": [
            "entries",
          ],
        },
      },
      {
        "id": "unusual_spends",
        "version": 1,
        "minAppVersion": "0.3.0",
        "featureKey": "workflows",
        "examples": [
          "anything unusual this month",
          "any odd expenses",
          "kuch ajeeb kharch hua kya",
          "koi unusual entry",
          "कुछ असामान्य खर्च हुआ क्या",
        ],
        "slots": [
          {
            "name": "period",
            "type": "Period",
            "default": "this",
          },
        ],
        "steps": [
          {
            "action": "unusual_entries",
            "args": {
              "period": "$period",
            },
          },
        ],
        "explain": {
          "instruction":
            "Point out the unusual entries and why they stand out compared with what is usual for their category. If there are none, say nothing looks unusual.",
          "template": "tmpl.unusual_spends",
        },
        "visual": {
          "kind": "TABLE",
          "title": "title.unusual_spends",
          "unit": "INR",
          "seriesFrom": [
            "entries",
          ],
        },
      },
      {
        "id": "savings_month",
        "version": 1,
        "minAppVersion": "0.3.0",
        "featureKey": "workflows",
        "examples": [
          "how much did I save",
          "how much have I saved this month",
          "kitna bachaya",
          "is mahine kitna bacha",
          "कितना बचाया",
          "इस महीने कितनी बचत हुई",
        ],
        "slots": [
          {
            "name": "period",
            "type": "Period",
            "default": "this",
          },
        ],
        "steps": [
          {
            "action": "savings_this_month",
            "args": {
              "period": "$period",
            },
          },
        ],
        "explain": {
          "template": "tmpl.savings_month",
        },
        "visual": {
          "kind": "STAT",
          "title": "title.savings_month",
          "unit": "INR",
          "seriesFrom": [
            "saved",
          ],
        },
      },
      {
        "id": "savings_trend",
        "version": 1,
        "minAppVersion": "0.3.0",
        "featureKey": "workflows",
        "examples": [
          "am I saving more than before",
          "how is my saving going over the months",
          "pehle se zyada bacha raha hoon kya",
          "bachat badh rahi hai kya",
          "क्या पहले से ज़्यादा बचत हो रही है",
        ],
        "slots": [],
        "steps": [
          {
            "action": "savings_this_month",
            "args": {
              "period": "this",
            },
          },
          {
            "action": "savings_this_month",
            "args": {
              "period": "last",
            },
          },
          {
            "action": "savings_this_month",
            "args": {
              "period": "last_2",
            },
          },
        ],
        "explain": {
          "instruction":
            "Compare saving over the last three months using the share of income saved in each (the amounts are private placeholders: never compare them). This month is not over yet, so say so if it looks lower; do not predict.",
          "template": "tmpl.savings_trend",
        },
        "visual": {
          "kind": "VBAR",
          "title": "title.savings_trend",
          "unit": "INR",
          "seriesFrom": [
            "s1.saved",
            "s2.saved",
            "s3.saved",
          ],
        },
      },
      {
        "id": "daily_average",
        "version": 1,
        "minAppVersion": "0.3.0",
        "featureKey": "workflows",
        "examples": [
          "average spend per day",
          "how much do I spend a day",
          "roz ka average kharch",
          "din ka kitna kharch hota hai",
          "रोज़ का औसत खर्च",
        ],
        "slots": [
          {
            "name": "period",
            "type": "Period",
            "default": "this",
          },
        ],
        "steps": [
          {
            "action": "spending_by_day",
            "args": {
              "period": "$period",
            },
          },
        ],
        "explain": {
          "template": "tmpl.daily_average",
        },
        "visual": {
          "kind": "LINE",
          "title": "title.daily_average",
          "unit": "INR",
          "seriesFrom": [
            "days",
          ],
        },
      },
      {
        "id": "days_left_plan",
        "version": 1,
        "minAppVersion": "0.3.0",
        "featureKey": "workflows",
        "examples": [
          "how much per day for the rest of the month",
          "how many days are left",
          "baaki mahine roz kitna",
          "kitne din bache hain",
          "बाकी महीने रोज़ कितना",
          "कितने दिन बचे हैं",
        ],
        "slots": [],
        "steps": [
          {
            "action": "days_left_in_period",
            "args": {
              "period": "this",
            },
          },
        ],
        "explain": {
          "template": "tmpl.days_left_plan",
        },
        "visual": {
          "kind": "STAT",
          "title": "title.days_left_plan",
          "unit": "INR",
          "seriesFrom": [
            "stat",
          ],
        },
      },
      {
        "id": "weekday_weekend",
        "version": 1,
        "minAppVersion": "0.3.0",
        "featureKey": "workflows",
        "examples": [
          "do I spend more on weekends",
          "weekend vs weekday spending",
          "weekend pe zyada kharch hota hai kya",
          "hafte ke din vs weekend",
          "क्या वीकेंड पर ज़्यादा खर्च होता है",
        ],
        "slots": [
          {
            "name": "period",
            "type": "Period",
            "default": "this",
          },
        ],
        "steps": [
          {
            "action": "spending_by_day",
            "args": {
              "period": "$period",
            },
          },
        ],
        "explain": {
          "instruction": "Compare spending per day on weekdays and at weekends, using the two averages given.",
          "template": "tmpl.weekday_weekend",
        },
        "visual": {
          "kind": "VBAR",
          "title": "title.weekday_weekend",
          "unit": "INR",
          "seriesFrom": [
            "week",
          ],
        },
      },
      {
        "id": "by_account",
        "version": 1,
        "minAppVersion": "0.3.0",
        "featureKey": "workflows",
        "examples": [
          "how much from each account",
          "which account did I spend from most",
          "kis account se kitna gaya",
          "card se kitna kharch hua",
          "किस खाते से कितना खर्च हुआ",
        ],
        "slots": [
          {
            "name": "period",
            "type": "Period",
            "default": "this",
          },
        ],
        "steps": [
          {
            "action": "spending_by_account",
            "args": {
              "period": "$period",
            },
          },
        ],
        "explain": {
          "template": "tmpl.by_account",
        },
        "visual": {
          "kind": "HBAR",
          "title": "title.by_account",
          "unit": "INR",
          "seriesFrom": [
            "accounts",
          ],
        },
      },
      {
        "id": "spent_on_words",
        "version": 1,
        "minAppVersion": "0.3.0",
        "featureKey": "workflows",
        "examples": [
          "how much on Ravi this month",
          "total on petrol",
          "how much did I spend on coffee",
          "petrol pe total kitna",
          "चाय पर कुल कितना",
        ],
        "slots": [
          {
            "name": "words",
            "type": "Words",
            "default": "",
          },
          {
            "name": "period",
            "type": "Period",
            "default": "this",
          },
        ],
        "steps": [
          {
            "action": "search_transactions",
            "args": {
              "words": "$words",
              "period": "$period",
            },
          },
        ],
        "explain": {
          "template": "tmpl.spent_on_words",
        },
        "visual": {
          "kind": "TABLE",
          "title": "title.spent_on_words",
          "unit": "INR",
          "seriesFrom": [
            "entries",
          ],
        },
      },
      {
        "id": "logging_gaps",
        "version": 1,
        "minAppVersion": "0.3.0",
        "featureKey": "workflows",
        "examples": [
          "did I miss logging any day",
          "which days did I not log",
          "kis din log nahi kiya",
          "koi din chhoota kya",
          "किस दिन लॉग नहीं किया",
        ],
        "slots": [
          {
            "name": "period",
            "type": "Period",
            "default": "this",
          },
        ],
        "steps": [
          {
            "action": "logging_gaps",
            "args": {
              "period": "$period",
            },
          },
        ],
        "explain": {
          "template": "tmpl.logging_gaps",
        },
        "visual": {
          "kind": "CALENDAR",
          "title": "title.logging_gaps",
          "unit": "COUNT",
          "seriesFrom": [
            "gaps",
          ],
        },
      },
      {
        "id": "no_spend_days",
        "version": 1,
        "minAppVersion": "0.3.0",
        "featureKey": "workflows",
        "examples": [
          "how many no-spend days",
          "no spend days this month",
          "kitne din kuch kharch nahi kiya",
          "no spend days kitne hue",
          "कितने दिन कुछ खर्च नहीं किया",
        ],
        "slots": [
          {
            "name": "period",
            "type": "Period",
            "default": "this",
          },
        ],
        "steps": [
          {
            "action": "no_spend_days",
            "args": {
              "period": "$period",
            },
          },
        ],
        "explain": {
          "template": "tmpl.no_spend_days",
        },
        "visual": {
          "kind": "STAT",
          "title": "title.no_spend_days",
          "unit": "COUNT",
          "seriesFrom": [
            "stat",
          ],
        },
      },
      {
        "id": "streak",
        "version": 1,
        "minAppVersion": "0.3.0",
        "featureKey": "workflows",
        "examples": [
          "what's my streak",
          "how many days in a row",
          "meri streak kitni hai",
          "lagatar kitne din",
          "मेरी स्ट्रीक कितनी है",
        ],
        "slots": [],
        "steps": [
          {
            "action": "streak_status",
            "args": {},
          },
        ],
        "explain": {
          "template": "tmpl.streak",
        },
        "visual": {
          "kind": "STAT",
          "title": "title.streak",
          "unit": "COUNT",
          "seriesFrom": [
            "stat",
          ],
        },
      },
      {
        "id": "review_waiting",
        "version": 1,
        "minAppVersion": "0.3.0",
        "featureKey": "workflows",
        "examples": [
          "anything to review",
          "what's waiting for review",
          "review mein kya pending hai",
          "kuch save karna baaki hai kya",
          "रिव्यू में क्या बाकी है",
        ],
        "slots": [],
        "steps": [
          {
            "action": "list_open_proposals",
            "args": {},
          },
        ],
        "explain": {
          "template": "tmpl.review_waiting",
        },
      },
      {
        "id": "what_learned",
        "version": 1,
        "minAppVersion": "0.3.0",
        "featureKey": "workflows",
        "examples": [
          "what have you learned",
          "what has Penny learned",
          "tumne kya seekha",
          "kya yaad rakha hai",
          "तुमने क्या सीखा",
        ],
        "slots": [],
        "steps": [
          {
            "action": "list_learned",
            "args": {},
          },
        ],
        "explain": {
          "template": "tmpl.what_learned",
        },
        "visual": {
          "kind": "TABLE",
          "title": "title.what_learned",
          "unit": "COUNT",
          "seriesFrom": [
            "learned",
          ],
        },
      },
      {
        "id": "month_summary",
        "version": 1,
        "minAppVersion": "0.3.0",
        "featureKey": "workflows",
        "examples": [
          "summarise my month",
          "give me a summary of this month",
          "is mahine ka summary",
          "mahina kaisa raha",
          "इस महीने का सारांश",
        ],
        "slots": [],
        "steps": [
          {
            "action": "top_categories",
            "args": {
              "period": "this",
              "count": "6",
            },
          },
          {
            "action": "savings_this_month",
            "args": {
              "period": "this",
            },
          },
          {
            "action": "budget_pace",
            "args": {
              "period": "this",
            },
          },
          {
            "action": "no_spend_days",
            "args": {
              "period": "this",
            },
          },
        ],
        "explain": {
          "instruction":
            "Summarise the month in two to four sentences: where money went, saving (share of income only), budget pace and no-spend days.",
          "template": "tmpl.month_summary",
        },
        "visual": {
          "kind": "DONUT",
          "title": "title.month_summary",
          "unit": "INR",
          "seriesFrom": [
            "s1.categories",
          ],
        },
      },
      {
        "id": "can_i_spend",
        "version": 1,
        "minAppVersion": "0.3.0",
        "featureKey": "workflows",
        "examples": [
          "can I spend 2000 on shoes today",
          "can I afford this today",
          "aaj 2000 kharch kar sakta hoon kya",
          "kya main ye le sakti hoon",
          "क्या आज 2000 खर्च कर सकते हैं",
        ],
        "slots": [
          {
            "name": "amount",
            "type": "Amount",
            "default": "",
          },
          {
            "name": "category",
            "type": "Category",
            "default": "",
          },
        ],
        "steps": [
          {
            "action": "safe_to_spend",
            "args": {
              "amount": "$amount",
            },
          },
          {
            "action": "get_budget_status",
            "args": {
              "period": "this",
              "category": "$category",
            },
          },
        ],
        "explain": {
          "instruction":
            "Say whether the amount fits today's safe-to-spend and the category's budget, using the band in the results. The safe-to-spend figures are private placeholders: never compute with them.",
          "template": "tmpl.can_i_spend",
        },
      },
    ],
    "models": {
      "voice": {
        "modelId": "whisper-tiny-int8",
        "version": "1",
        "baseUrl": "https://pub-8ec4ba34c57b44f49a3d8c31456ef747.r2.dev/voice/1",
        "minAppVersion": 5,
        "languages": [
          "en",
          "hi",
        ],
        "files": [
          {
            "name": "tiny-encoder.int8.onnx",
            "sizeBytes": 12937772,
            "sha256": "d24fb083ae3b1041fc24e97971d60e280c9342201fbb67b0ab428a8b4a51a434",
            "role": "encoder",
          },
          {
            "name": "tiny-decoder.int8.onnx",
            "sizeBytes": 89855401,
            "sha256": "d2fece8dd42771f1df975c6c0445770d0c292bf7547c2cae04a6c0cc57540925",
            "role": "decoder",
          },
          {
            "name": "tiny-tokens.txt",
            "sizeBytes": 816730,
            "sha256": "b34b360dbb493e781e479794586d661700670d65564001f23024971d1f2fa126",
            "role": "tokens",
          },
          {
            "name": "silero_vad.onnx",
            "sizeBytes": 643854,
            "sha256": "9e2449e1087496d8d4caba907f23e0bd3f78d91fa552479bb9c23ac09cbb1fd6",
            "role": "vad",
          },
          {
            "name": "selftest-1.wav",
            "sizeBytes": 148096,
            "sha256": "f2e48bd306105c10d3330e65d82ec62e5b7c479949aa5f77bb46cfb699942423",
            "role": "clip",
          },
        ],
        "deviceBar": {
          "minSdk": 26,
          "abis": [
            "arm64-v8a",
          ],
          "minRamMb": 2500,
          "spaceFactor": 2,
        },
        "selfTest": [
          {
            "file": "selftest-1.wav",
            "expectedText": "auto 250 and a dinner 300",
          },
        ],
      },
    },
    "playbooks": [
      {
        "format": 2,
        "id": "overspend_why",
        "version": 1,
        "minAppVersion": "0.3.0",
        "featureKey": "workflows",
        "goal": "Explain why a category is over budget and what to do about it",
        "returns": "The cause (a few big entries, many small ones, a weekday pattern or a trend) and one practical action",
        "examples": [
          "why did I overspend on food",
          "why is my budget tight this month",
          "food pe itna zyada kyun gaya",
          "budget kyun tight hai",
          "खाने पर इतना ज़्यादा क्यों गया",
        ],
        "slots": [
          {
            "name": "category",
            "type": "Category",
            "required": true,
            "resolve": "over_pace_categories",
            "ask": "ASK_WHICH_CATEGORY",
          },
          {
            "name": "period",
            "type": "Period",
            "default": "this",
          },
        ],
        "open": [
          {
            "id": "r1",
            "action": "budget_pace",
            "args": {
              "period": "$period",
            },
          },
          {
            "id": "r2",
            "action": "query_ledger",
            "args": {
              "category": "$category",
              "period": "$period",
              "measure": "sum",
              "group_by": "none",
              "top": "5",
            },
          },
          {
            "id": "r3",
            "action": "compare_months",
            "args": {
              "period_a": "last",
              "period_b": "$period",
              "category": "$category",
            },
          },
        ],
        "agent": {
          "mode": "investigate",
          "extraTools": [
            "query_ledger",
            "category_trend",
            "safe_to_spend",
          ],
          "maxExtraSteps": 3,
          "mayAsk": true,
          "mayPropose": [
            "set_budget",
          ],
          "mayRevisePlan": true,
          "knowledge": [],
          "guidance": "Find the cause. End with one practical action. Offer a limit change only if the user is over pace.",
        },
        "answer": {
          "template": "tmpl.overspend_why",
          "maxWords": 120,
          "followups": [
            "compare_last_month",
            "plan_budget",
          ],
        },
      },
      {
        "format": 2,
        "id": "budget_health",
        "version": 1,
        "minAppVersion": "0.3.0",
        "featureKey": "workflows",
        "goal": "Say how this period is going against the budgets",
        "returns": "Which categories are over pace, how saving is going as a share of income, and the logging streak",
        "examples": [
          "how am I doing this month",
          "how is my budget doing",
          "is mahine kaisa chal raha hai",
          "budget kaisa chal raha hai",
          "इस महीने कैसा चल रहा है",
        ],
        "slots": [
          {
            "name": "period",
            "type": "Period",
            "default": "this",
          },
        ],
        "open": [
          {
            "id": "r1",
            "action": "budget_pace",
            "args": {
              "period": "$period",
            },
          },
          {
            "id": "r2",
            "action": "savings_this_month",
            "args": {
              "period": "$period",
            },
          },
          {
            "id": "r3",
            "action": "streak_status",
            "args": {},
          },
        ],
        "agent": {
          "mode": "explain",
          "extraTools": [
            "get_budget_status",
          ],
          "maxExtraSteps": 1,
          "mayAsk": false,
          "mayPropose": [],
          "mayRevisePlan": false,
          "knowledge": [],
          "guidance": "Encouraging and practical. Use the share of income saved; the amount is private.",
        },
        "answer": {
          "template": "tmpl.budget_health",
          "maxWords": 120,
          "followups": [
            "overspend_why",
            "plan_budget",
          ],
        },
      },
      {
        "format": 2,
        "id": "month_summary",
        "version": 1,
        "minAppVersion": "0.3.0",
        "featureKey": "workflows",
        "goal": "Summarise the period in a few sentences",
        "returns": "Where money went, saving as a share of income, budget pace and no-spend days",
        "examples": [
          "summarise my month",
          "give me a summary of this month",
          "is mahine ka summary",
          "mahina kaisa raha",
          "इस महीने का सारांश",
        ],
        "slots": [
          {
            "name": "period",
            "type": "Period",
            "default": "this",
          },
        ],
        "open": [
          {
            "id": "r1",
            "action": "top_categories",
            "args": {
              "period": "$period",
              "count": "6",
            },
          },
          {
            "id": "r2",
            "action": "savings_this_month",
            "args": {
              "period": "$period",
            },
          },
          {
            "id": "r3",
            "action": "budget_pace",
            "args": {
              "period": "$period",
            },
          },
          {
            "id": "r4",
            "action": "no_spend_days",
            "args": {
              "period": "$period",
            },
          },
        ],
        "agent": {
          "mode": "explain",
          "extraTools": [
            "spending_by_day",
          ],
          "maxExtraSteps": 1,
          "mayAsk": false,
          "mayPropose": [],
          "mayRevisePlan": false,
          "knowledge": [],
          "guidance": "Two to four sentences: where money went, saving as a share of income only, budget pace and no-spend days.",
        },
        "answer": {
          "template": "tmpl.month_summary",
          "maxWords": 120,
          "followups": [
            "budget_health",
            "plan_budget",
          ],
        },
      },
      {
        "format": 2,
        "id": "can_i_spend",
        "version": 1,
        "minAppVersion": "0.3.0",
        "featureKey": "workflows",
        "goal": "Say whether an amount fits today's safe-to-spend and the category's budget",
        "returns": "Yes, no or tight, with the reason from the band and the category's budget",
        "examples": [
          "can I spend 2000 on shoes today",
          "can I afford this today",
          "aaj 2000 kharch kar sakta hoon kya",
          "kya main ye le sakti hoon",
          "क्या आज 2000 खर्च कर सकते हैं",
        ],
        "slots": [
          {
            "name": "amount",
            "type": "Amount",
            "required": true,
          },
        ],
        "open": [
          {
            "id": "r1",
            "action": "safe_to_spend",
            "args": {
              "amount": "$amount",
            },
          },
          {
            "id": "r2",
            "action": "get_budget_status",
            "args": {
              "period": "this",
            },
          },
        ],
        "agent": {
          "mode": "explain",
          "extraTools": [
            "budget_pace",
          ],
          "maxExtraSteps": 1,
          "mayAsk": false,
          "mayPropose": [],
          "mayRevisePlan": false,
          "knowledge": [],
          "guidance": "Use the band in the results. The safe-to-spend figures are private references: never compute with them.",
        },
        "answer": {
          "template": "tmpl.can_i_spend",
          "maxWords": 120,
          "followups": [
            "budget_health",
          ],
        },
      },
      {
        "format": 2,
        "id": "compare_last_month",
        "version": 1,
        "minAppVersion": "0.3.0",
        "featureKey": "workflows",
        "goal": "Compare spending so far this period with the last one",
        "returns": "This period's spending next to last period's, with the change",
        "examples": [
          "did I spend more than last month",
          "compare with last month",
          "compare food with last month",
          "pichle mahine se zyada kharch hua kya",
          "pichle mahine se compare karo",
          "पिछले महीने से ज़्यादा खर्च हुआ क्या",
        ],
        "slots": [
          {
            "name": "category",
            "type": "Category",
            "required": false,
            "default": "",
          },
        ],
        "open": [
          {
            "id": "r1",
            "action": "compare_months",
            "args": {
              "period_a": "last",
              "period_b": "this",
              "category": "$category",
            },
          },
        ],
        "agent": {
          "mode": "explain",
          "extraTools": [
            "query_ledger",
          ],
          "maxExtraSteps": 2,
          "mayAsk": false,
          "mayPropose": [],
          "mayRevisePlan": false,
          "knowledge": [],
          "guidance": "This period is not over yet: say so if it is lower, and do not predict.",
        },
        "answer": {
          "template": "tmpl.compare_last_month",
          "maxWords": 120,
          "followups": [
            "overspend_why",
          ],
        },
      },
      {
        "format": 2,
        "id": "plan_budget",
        "version": 1,
        "minAppVersion": "0.3.0",
        "featureKey": "workflows",
        "goal": "Plan the budget for a period from how the last ones went",
        "returns": "A short explanation and the proposed limits as rows to edit before saving",
        "examples": [
          "set my budget for next month based on this month",
          "plan my budget for next month",
          "make my budget so I save more",
          "this month I overspent, fix next month",
          "agle mahine ka budget bana do",
          "अगले महीने का बजट बनाओ",
        ],
        "slots": [
          {
            "name": "target_period",
            "type": "Period",
            "required": false,
            "default": "next",
          },
          {
            "name": "basis",
            "type": "Words",
            "required": false,
            "default": "this_period",
          },
          {
            "name": "save_more",
            "type": "Amount",
            "required": false,
            "default": "",
          },
        ],
        "open": [
          {
            "id": "r1",
            "action": "budget_basis",
            "args": {
              "basis": "$basis",
              "target_period": "$target_period",
            },
          },
          {
            "id": "r2",
            "action": "get_budget_status",
            "args": {
              "period": "$target_period",
            },
          },
          {
            "id": "r3",
            "action": "recurring_detector",
            "args": {},
          },
        ],
        "agent": {
          "mode": "investigate",
          "extraTools": [
            "query_ledger",
            "category_trend",
            "suggest_limits",
          ],
          "maxExtraSteps": 3,
          "mayAsk": true,
          "mayPropose": [
            "set_budget",
            "copy_budgets_from_last_month",
          ],
          "mayRevisePlan": true,
          "knowledge": [],
          "guidance":
            "Pick a strategy for suggest_limits from the facts, then propose one set_budget row per category with the suggested limit as a reference. Never write an amount. Say what was kept, trimmed or set aside, and that every row can be edited before saving.",
        },
        "answer": {
          "template": "tmpl.plan_budget",
          "maxWords": 120,
          "followups": [
            "budget_health",
          ],
        },
      },
      {
        "format": 2,
        "id": "diagnose_spending",
        "version": 1,
        "minAppVersion": "0.3.0",
        "featureKey": "workflows",
        "goal": "Say where, when and why spending went over, and where the period will end",
        "returns":
          "The overrun or change with its size, the days and entries behind it, the 1 or 2 strongest explanations with evidence, the period-end forecast, and what changes would save",
        "examples": [
          "where did I overspend this month apart from EMI",
          "why is food so high",
          "which day did I spend most on food",
          "will I stay within budget",
          "what are my spending habits",
          "is mahine kahan zyada kharch hua EMI chhod ke",
          "food pe itna kyun gaya",
          "kis din sabse zyada kharch hua",
          "इस महीने EMI छोड़कर कहाँ ज़्यादा खर्च हुआ",
          "खाने पर इतना क्यों गया",
        ],
        "slots": [],
        "open": [
          {
            "id": "r1",
            "action": "diagnose_spending",
            "args": {},
          },
        ],
        "agent": {
          "mode": "explain",
          "extraTools": [],
          "maxExtraSteps": 0,
          "mayAsk": false,
          "mayPropose": [],
          "mayRevisePlan": false,
          "knowledge": [],
          "guidance":
            "Lead with the verdict. Use only the findings' amounts (as refs), counts, dates and claims, in the order given. Merge and smooth them; add nothing. Say changes only as \"if you…, you'd save…\".",
        },
        "answer": {
          "template": "tmpl.diagnose_spending",
          "maxWords": 120,
          "followups": [],
        },
      },
    ],
  },
  "prod": {
    "meta": {
      "schemaVersion": 1,
      "configVersion": 2,
      "channel": "prod",
      "issuedAt": "2026-11-17T00:00:00Z",
    },
    "modelPolicy": {
      "default": {
        "understand": [
          "local.understand",
          "cloud.small",
        ],
        "ask_reply": [
          "code",
          "local.understand",
          "cloud.small",
        ],
        "loop_turn": [
          "cloud.small",
        ],
        "explain": [
          "cloud.small",
        ],
      },
    },
    "killSwitches": {},
    "features": {
      "screens_all": [
        "free",
      ],
      "reads_basic": [
        "free",
      ],
      "mistake_check": [
        "free",
      ],
      "insights": [
        "free",
      ],
      "quotes": [
        "free",
      ],
    },
    "limits": {
      "agentLoop": {
        "free": {
          "turns": 3,
          "tools": 3,
          "asks": 1,
          "revisions": 1,
          "seconds": 20,
        },
        "pro": {
          "turns": 5,
          "tools": 6,
          "asks": 2,
          "revisions": 2,
          "seconds": 30,
        },
        "max": {
          "turns": 7,
          "tools": 10,
          "asks": 2,
          "revisions": 2,
          "seconds": 40,
        },
      },
      "mistakeCheck": {
        "categoryMinEntries": 3,
        "categorySharePercent": 70,
        "extraZeroMinEntries": 3,
        "extraZeroTolerancePercent": 20,
        "keywordOutlierMinEntries": 3,
        "outlierSpreads": 4,
        "categoryOutlierMinEntries": 5,
        "categoryOutlierTimes": 5,
      },
      "budgetWarning": {
        "thresholds": [
          80,
          100,
        ],
      },
      "quotes": {
        "bigPurchaseTimes": 3,
        "repeatCount": 3,
        "repeatDays": 7,
        "smallMaxPercentOfUsual": 150,
        "minHistoryEntries": 5,
        "noRepeatDays": 30,
        "streakMilestones": [
          7,
          14,
          30,
          60,
          100,
          200,
          365,
        ],
      },
      "insights": {
        "paceMinElapsedDays": 3,
        "paceBandPercent": 5,
        "repetitionMinCount": 2,
        "repetitionDays": 7,
        "lastMonthMinDifferenceMinor": 10000,
        "streakMinDays": 3,
        "firstMinOtherEntries": 3,
        "noSpendMinDays": 2,
      },
    },
    "content": {
      "version": 1,
      "items": [
        {
          "id": "q-franklin-leak",
          "type": "quote",
          "lang": "en",
          "tags": {
            "situation": [
              "small_leaks",
            ],
            "tone": "cautionary",
          },
          "body": "Beware of little expenses; a small leak will sink a great ship.",
          "source": "Benjamin Franklin, The Way to Wealth (1758)",
        },
        {
          "id": "q-pp-essential-1",
          "type": "quote",
          "lang": "en",
          "tags": {
            "situation": [
              "essential",
            ],
            "tone": "encouraging",
          },
          "body": "Paying for what you need is not a leak. It is the plan working.",
          "source": "Penny Pulse",
        },
        {
          "id": "q-pp-essential-2",
          "type": "quote",
          "lang": "en",
          "tags": {
            "situation": [
              "essential",
            ],
            "tone": "encouraging",
          },
          "body": "Rent, bills, medicine: the basics come first, and that is exactly right.",
          "source": "Penny Pulse",
        },
        {
          "id": "q-pp-budget-1",
          "type": "quote",
          "lang": "en",
          "tags": {
            "situation": [
              "budget_crossed",
            ],
            "tone": "cautionary",
          },
          "body": "A limit is a promise to your future self. Notice it, then decide.",
          "source": "Penny Pulse",
        },
        {
          "id": "q-pp-budget-2",
          "type": "quote",
          "lang": "en",
          "tags": {
            "situation": [
              "budget_crossed",
            ],
            "tone": "reflective",
          },
          "body": "You are near the line. A short pause now keeps the rest of the month calm.",
          "source": "Penny Pulse",
        },
        {
          "id": "q-pp-big-1",
          "type": "quote",
          "lang": "en",
          "tags": {
            "situation": [
              "big_purchase",
            ],
            "tone": "reflective",
          },
          "body": "A big purchase is fine when it is chosen. Was this one chosen?",
          "source": "Penny Pulse",
        },
        {
          "id": "q-pp-big-2",
          "type": "quote",
          "lang": "en",
          "tags": {
            "situation": [
              "big_purchase",
            ],
            "tone": "reflective",
          },
          "body": "You pay once and use it for a long time. Will you still be using it?",
          "source": "Penny Pulse",
        },
        {
          "id": "q-pp-leak-1",
          "type": "quote",
          "lang": "en",
          "tags": {
            "situation": [
              "small_leaks",
            ],
            "tone": "reflective",
          },
          "body": "Small amounts add up quietly. Writing them down is how you keep them honest.",
          "source": "Penny Pulse",
        },
        {
          "id": "q-pp-leak-2",
          "type": "quote",
          "lang": "en",
          "tags": {
            "situation": [
              "small_leaks",
            ],
            "tone": "cautionary",
          },
          "body": "Fifty rupees a day is about eighteen thousand a year. Small things have long shadows.",
          "source": "Penny Pulse",
        },
        {
          "id": "q-pp-income-1",
          "type": "quote",
          "lang": "en",
          "tags": {
            "situation": [
              "income",
            ],
            "tone": "encouraging",
          },
          "body": "Money in is a chance to decide, not only to spend. Set a little aside first.",
          "source": "Penny Pulse",
        },
        {
          "id": "q-pp-income-2",
          "type": "quote",
          "lang": "en",
          "tags": {
            "situation": [
              "income",
            ],
            "tone": "encouraging",
          },
          "body": "Pay yourself first, even if it is small. Small and regular beats large and rare.",
          "source": "Penny Pulse",
        },
        {
          "id": "q-pp-milestone-1",
          "type": "quote",
          "lang": "en",
          "tags": {
            "situation": [
              "milestone",
            ],
            "tone": "celebratory",
          },
          "body": "Another day logged. Quiet habits build loud results.",
          "source": "Penny Pulse",
        },
        {
          "id": "q-pp-milestone-2",
          "type": "quote",
          "lang": "en",
          "tags": {
            "situation": [
              "milestone",
            ],
            "tone": "celebratory",
          },
          "body": "You keep showing up. That is the whole trick, and you are doing it.",
          "source": "Penny Pulse",
        },
        {
          "id": "i-pace-over",
          "type": "insight_text",
          "lang": "en",
          "tags": {
            "situation": [
              "pace_over",
            ],
          },
          "body": "{category} is at {percent}% of its limit with {elapsed}% of the month gone, a little ahead of pace.",
        },
        {
          "id": "i-pace-on",
          "type": "insight_text",
          "lang": "en",
          "tags": {
            "situation": [
              "pace_on",
            ],
          },
          "body": "{category} is at {percent}% of its limit with {elapsed}% of the month gone, right on pace.",
        },
        {
          "id": "i-pace-under",
          "type": "insight_text",
          "lang": "en",
          "tags": {
            "situation": [
              "pace_under",
            ],
          },
          "body": "{category} is at {percent}% of its limit with {elapsed}% of the month gone, comfortably under pace.",
        },
        {
          "id": "i-last-less",
          "type": "insight_text",
          "lang": "en",
          "tags": {
            "situation": [
              "vs_last_month_less",
            ],
          },
          "body": "{amount} less on {category} than at this point last month.",
        },
        {
          "id": "i-last-more",
          "type": "insight_text",
          "lang": "en",
          "tags": {
            "situation": [
              "vs_last_month_more",
            ],
          },
          "body": "{amount} more on {category} than at this point last month.",
        },
        {
          "id": "i-repeat",
          "type": "insight_text",
          "lang": "en",
          "tags": {
            "situation": [
              "repetition",
            ],
          },
          "body": "{count} {category} entries in the last {days} days.",
        },
        {
          "id": "i-streak",
          "type": "insight_text",
          "lang": "en",
          "tags": {
            "situation": [
              "streak",
            ],
          },
          "body": "{days} days logged in a row.",
        },
        {
          "id": "i-first-expense",
          "type": "insight_text",
          "lang": "en",
          "tags": {
            "situation": [
              "first_expense",
            ],
          },
          "body": "First {category} entry this month.",
        },
        {
          "id": "i-first-income",
          "type": "insight_text",
          "lang": "en",
          "tags": {
            "situation": [
              "first_income",
            ],
          },
          "body": "First {category} logged this month.",
        },
        {
          "id": "i-no-spend",
          "type": "insight_text",
          "lang": "en",
          "tags": {
            "situation": [
              "no_spend",
            ],
          },
          "body": "{count} no-spend days this month so far.",
        },
        {
          "id": "t-tmpl.balance_all-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.balance_all",
            ],
          },
          "body": "You have {total} across {count} {count|account|accounts}.",
        },
        {
          "id": "t-tmpl.balance_all-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.balance_all",
            ],
          },
          "body": "Aapke {count} {count|account|accounts} mein kul {total} hai.",
        },
        {
          "id": "t-tmpl.balance_all-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.balance_all",
            ],
          },
          "body": "आपके {count} {count|खाते|खातों} में कुल {total} है।",
        },
        {
          "id": "t-tmpl.safe_to_spend_today-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.safe_to_spend_today",
            ],
          },
          "body": "You can still spend {left_today} today.",
        },
        {
          "id": "t-tmpl.safe_to_spend_today-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.safe_to_spend_today",
            ],
          },
          "body": "Aaj aap abhi {left_today} aur kharch kar sakte hain.",
        },
        {
          "id": "t-tmpl.safe_to_spend_today-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.safe_to_spend_today",
            ],
          },
          "body": "आज आप अभी {left_today} और खर्च कर सकते हैं।",
        },
        {
          "id": "t-tmpl.safe_to_spend_today.overspent-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.safe_to_spend_today.overspent",
            ],
          },
          "body": "You've spent {spent_today} today, more than today's {today}.",
        },
        {
          "id": "t-tmpl.safe_to_spend_today.overspent-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.safe_to_spend_today.overspent",
            ],
          },
          "body": "Aaj {spent_today} kharch ho gaya, jo aaj ke {today} se zyada hai.",
        },
        {
          "id": "t-tmpl.safe_to_spend_today.overspent-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.safe_to_spend_today.overspent",
            ],
          },
          "body": "आज {spent_today} खर्च हो गया, जो आज के {today} से ज़्यादा है।",
        },
        {
          "id": "t-tmpl.spend_in_period-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.spend_in_period",
            ],
          },
          "body": "You spent {spent} on {category}.",
        },
        {
          "id": "t-tmpl.spend_in_period-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.spend_in_period",
            ],
          },
          "body": "{category} pe {spent} kharch hua.",
        },
        {
          "id": "t-tmpl.spend_in_period-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.spend_in_period",
            ],
          },
          "body": "{category} पर {spent} खर्च हुआ।",
        },
        {
          "id": "t-tmpl.spend_in_period.all-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.spend_in_period.all",
            ],
          },
          "body": "You spent {spent} in total.",
        },
        {
          "id": "t-tmpl.spend_in_period.all-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.spend_in_period.all",
            ],
          },
          "body": "Kul {spent} kharch hua.",
        },
        {
          "id": "t-tmpl.spend_in_period.all-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.spend_in_period.all",
            ],
          },
          "body": "कुल {spent} खर्च हुआ।",
        },
        {
          "id": "t-tmpl.budget_status_category-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.budget_status_category",
            ],
          },
          "body": "{category}: {left} left of {limit} ({used_pct} used).",
        },
        {
          "id": "t-tmpl.budget_status_category-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.budget_status_category",
            ],
          },
          "body": "{category}: {limit} mein se {left} bacha hai ({used_pct} use hua).",
        },
        {
          "id": "t-tmpl.budget_status_category-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.budget_status_category",
            ],
          },
          "body": "{category}: {limit} में से {left} बचा है ({used_pct} इस्तेमाल हुआ)।",
        },
        {
          "id": "t-tmpl.budget_status_category.over-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.budget_status_category.over",
            ],
          },
          "body": "{category} is {over} over its {limit} limit.",
        },
        {
          "id": "t-tmpl.budget_status_category.over-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.budget_status_category.over",
            ],
          },
          "body": "{category} apni {limit} ki limit se {over} upar hai.",
        },
        {
          "id": "t-tmpl.budget_status_category.over-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.budget_status_category.over",
            ],
          },
          "body": "{category} अपनी {limit} की सीमा से {over} ऊपर है।",
        },
        {
          "id": "t-tmpl.budget_status_category.all-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.budget_status_category.all",
            ],
          },
          "body": "{total_left} left across {count} {count|budget|budgets}; {over_count} over the limit.",
        },
        {
          "id": "t-tmpl.budget_status_category.all-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.budget_status_category.all",
            ],
          },
          "body": "{count} {count|budget|budgets} mein kul {total_left} bacha hai; {over_count} limit se upar.",
        },
        {
          "id": "t-tmpl.budget_status_category.all-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.budget_status_category.all",
            ],
          },
          "body": "{count} बजट में कुल {total_left} बचा है; {over_count} सीमा से ऊपर।",
        },
        {
          "id": "t-tmpl.budget_tight-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.budget_tight",
            ],
          },
          "body": "{count} {count|budget is|budgets are} moving too fast: {names}.",
        },
        {
          "id": "t-tmpl.budget_tight-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.budget_tight",
            ],
          },
          "body": "{count} {count|budget bahut tezi se kharch ho raha hai|budget bahut tezi se kharch ho rahe hain}: {names}.",
        },
        {
          "id": "t-tmpl.budget_tight-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.budget_tight",
            ],
          },
          "body": "{count} बजट बहुत तेज़ी से खर्च {count|हो रहा है|हो रहे हैं}: {names}।",
        },
        {
          "id": "t-tmpl.budget_tight.none-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.budget_tight.none",
            ],
          },
          "body": "No budget is moving too fast right now.",
        },
        {
          "id": "t-tmpl.budget_tight.none-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.budget_tight.none",
            ],
          },
          "body": "Abhi koi budget tezi se kharch nahi ho raha.",
        },
        {
          "id": "t-tmpl.budget_tight.none-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.budget_tight.none",
            ],
          },
          "body": "अभी कोई बजट तेज़ी से खर्च नहीं हो रहा।",
        },
        {
          "id": "t-tmpl.budget_health-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.budget_health",
            ],
          },
          "body": "{elapsed} of the month has gone and your logging streak is {current} {current|day|days}.",
        },
        {
          "id": "t-tmpl.budget_health-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.budget_health",
            ],
          },
          "body": "Mahine ka {elapsed} nikal gaya hai aur aapki logging streak {current} din ki hai.",
        },
        {
          "id": "t-tmpl.budget_health-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.budget_health",
            ],
          },
          "body": "महीने का {elapsed} बीत गया है और आपकी लॉगिंग स्ट्रीक {current} दिन की है।",
        },
        {
          "id": "t-tmpl.where_money_went-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.where_money_went",
            ],
          },
          "body": "Most went to {top_category}: {top_amount} ({top_share} of spending).",
        },
        {
          "id": "t-tmpl.where_money_went-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.where_money_went",
            ],
          },
          "body": "Sabse zyada {top_category} pe gaya: {top_amount} (kharch ka {top_share}).",
        },
        {
          "id": "t-tmpl.where_money_went-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.where_money_went",
            ],
          },
          "body": "सबसे ज़्यादा {top_category} पर गया: {top_amount} (खर्च का {top_share})।",
        },
        {
          "id": "t-tmpl.compare_last_month-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.compare_last_month",
            ],
          },
          "body": "So far this month you've spent {spent_now}; last month it was {spent_before}.",
        },
        {
          "id": "t-tmpl.compare_last_month-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.compare_last_month",
            ],
          },
          "body": "Is mahine ab tak {spent_now} kharch hua; pichle mahine {spent_before} tha.",
        },
        {
          "id": "t-tmpl.compare_last_month-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.compare_last_month",
            ],
          },
          "body": "इस महीने अब तक {spent_now} खर्च हुआ; पिछले महीने {spent_before} था।",
        },
        {
          "id": "t-tmpl.category_trend-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.category_trend",
            ],
          },
          "body": "{category}: {last_month} last month against {previous_average} a month before that.",
        },
        {
          "id": "t-tmpl.category_trend-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.category_trend",
            ],
          },
          "body": "{category}: pichle mahine {last_month}, usse pehle ka average {previous_average}.",
        },
        {
          "id": "t-tmpl.category_trend-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.category_trend",
            ],
          },
          "body": "{category}: पिछले महीने {last_month}, उससे पहले औसतन {previous_average}।",
        },
        {
          "id": "t-tmpl.category_trend.first-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.category_trend.first",
            ],
          },
          "body": "{category}: {this_so_far} so far this month. There is not enough history yet to show a trend.",
        },
        {
          "id": "t-tmpl.category_trend.first-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.category_trend.first",
            ],
          },
          "body": "{category}: is mahine ab tak {this_so_far}. Trend dikhane ke liye abhi itna history nahi hai.",
        },
        {
          "id": "t-tmpl.category_trend.first-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.category_trend.first",
            ],
          },
          "body": "{category}: इस महीने अब तक {this_so_far}। रुझान दिखाने के लिए अभी इतना इतिहास नहीं है।",
        },
        {
          "id": "t-tmpl.category_trend.up-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.category_trend.up",
            ],
          },
          "body": "{category} is going up: {last_month} last month against {previous_average} a month before that.",
        },
        {
          "id": "t-tmpl.category_trend.up-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.category_trend.up",
            ],
          },
          "body": "{category} badh raha hai: pichle mahine {last_month}, usse pehle ka average {previous_average}.",
        },
        {
          "id": "t-tmpl.category_trend.up-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.category_trend.up",
            ],
          },
          "body": "{category} बढ़ रहा है: पिछले महीने {last_month}, उससे पहले औसतन {previous_average}।",
        },
        {
          "id": "t-tmpl.category_trend.down-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.category_trend.down",
            ],
          },
          "body": "{category} is coming down: {last_month} last month against {previous_average} a month before that.",
        },
        {
          "id": "t-tmpl.category_trend.down-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.category_trend.down",
            ],
          },
          "body": "{category} kam ho raha hai: pichle mahine {last_month}, usse pehle ka average {previous_average}.",
        },
        {
          "id": "t-tmpl.category_trend.down-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.category_trend.down",
            ],
          },
          "body": "{category} कम हो रहा है: पिछले महीने {last_month}, उससे पहले औसतन {previous_average}।",
        },
        {
          "id": "t-tmpl.diagnose_spending-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.diagnose_spending",
            ],
          },
          "body": "Here is what your logged spending shows.",
        },
        {
          "id": "t-tmpl.diagnose_spending-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.diagnose_spending",
            ],
          },
          "body": "Aapke logged kharch se yeh dikhta hai.",
        },
        {
          "id": "t-tmpl.diagnose_spending-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.diagnose_spending",
            ],
          },
          "body": "आपके दर्ज खर्च से यह दिखता है।",
        },
        {
          "id": "t-tmpl.overspend_why-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.overspend_why",
            ],
          },
          "body": "{category} is at {used_pct} of its limit with {elapsed} of the month gone.",
        },
        {
          "id": "t-tmpl.overspend_why-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.overspend_why",
            ],
          },
          "body": "{category} apni limit ke {used_pct} pe hai aur mahine ka {elapsed} gaya hai.",
        },
        {
          "id": "t-tmpl.overspend_why-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.overspend_why",
            ],
          },
          "body": "{category} अपनी सीमा के {used_pct} पर है और महीने का {elapsed} बीत गया है।",
        },
        {
          "id": "t-tmpl.biggest_spends-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.biggest_spends",
            ],
          },
          "body": "Your biggest expense was {top_amount} on {top_category} ({top_date}).",
        },
        {
          "id": "t-tmpl.biggest_spends-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.biggest_spends",
            ],
          },
          "body": "Sabse bada kharch {top_category} pe {top_amount} tha ({top_date}).",
        },
        {
          "id": "t-tmpl.biggest_spends-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.biggest_spends",
            ],
          },
          "body": "सबसे बड़ा खर्च {top_category} पर {top_amount} था ({top_date})।",
        },
        {
          "id": "t-tmpl.unusual_spends-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.unusual_spends",
            ],
          },
          "body": "{count} {count|entry looks|entries look} unusual; the biggest is {top_amount} on {top_category}.",
        },
        {
          "id": "t-tmpl.unusual_spends-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.unusual_spends",
            ],
          },
          "body": "{count} {count|entry alag lag rahi hai|entries alag lag rahi hain}; sabse badi {top_category} pe {top_amount}.",
        },
        {
          "id": "t-tmpl.unusual_spends-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.unusual_spends",
            ],
          },
          "body": "{count} एंट्री असामान्य {count|लग रही है|लग रही हैं}; सबसे बड़ी {top_category} पर {top_amount}।",
        },
        {
          "id": "t-tmpl.unusual_spends.none-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.unusual_spends.none",
            ],
          },
          "body": "Nothing looks unusual this month.",
        },
        {
          "id": "t-tmpl.unusual_spends.none-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.unusual_spends.none",
            ],
          },
          "body": "Is mahine kuch alag nahi laga.",
        },
        {
          "id": "t-tmpl.unusual_spends.none-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.unusual_spends.none",
            ],
          },
          "body": "इस महीने कुछ असामान्य नहीं लगा।",
        },
        {
          "id": "t-tmpl.savings_month-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.savings_month",
            ],
          },
          "body": "You've saved {saved} so far this month.",
        },
        {
          "id": "t-tmpl.savings_month-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.savings_month",
            ],
          },
          "body": "Is mahine ab tak {saved} bachaya.",
        },
        {
          "id": "t-tmpl.savings_month-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.savings_month",
            ],
          },
          "body": "इस महीने अब तक {saved} बचाए।",
        },
        {
          "id": "t-tmpl.savings_month.share-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.savings_month.share",
            ],
          },
          "body": "You've saved {saved} so far this month, {saved_pct} of your income.",
        },
        {
          "id": "t-tmpl.savings_month.share-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.savings_month.share",
            ],
          },
          "body": "Is mahine ab tak {saved} bachaya, income ka {saved_pct}.",
        },
        {
          "id": "t-tmpl.savings_month.share-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.savings_month.share",
            ],
          },
          "body": "इस महीने अब तक {saved} बचाए, आमदनी का {saved_pct}।",
        },
        {
          "id": "t-tmpl.savings_month.negative-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.savings_month.negative",
            ],
          },
          "body": "You've spent {saved} more than came in this month.",
        },
        {
          "id": "t-tmpl.savings_month.negative-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.savings_month.negative",
            ],
          },
          "body": "Is mahine aamdani se {saved} zyada kharch hua.",
        },
        {
          "id": "t-tmpl.savings_month.negative-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.savings_month.negative",
            ],
          },
          "body": "इस महीने आमदनी से {saved} ज़्यादा खर्च हुआ।",
        },
        {
          "id": "t-tmpl.savings_trend-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.savings_trend",
            ],
          },
          "body": "Saved this month: {s1.saved}; last month: {s2.saved}.",
        },
        {
          "id": "t-tmpl.savings_trend-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.savings_trend",
            ],
          },
          "body": "Is mahine bachat: {s1.saved}; pichle mahine: {s2.saved}.",
        },
        {
          "id": "t-tmpl.savings_trend-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.savings_trend",
            ],
          },
          "body": "इस महीने बचत: {s1.saved}; पिछले महीने: {s2.saved}।",
        },
        {
          "id": "t-tmpl.daily_average-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.daily_average",
            ],
          },
          "body": "You've spent {average_per_day} a day on average over {days_passed} {days_passed|day|days}.",
        },
        {
          "id": "t-tmpl.daily_average-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.daily_average",
            ],
          },
          "body": "Pichle {days_passed} din mein roz ka average {average_per_day} raha.",
        },
        {
          "id": "t-tmpl.daily_average-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.daily_average",
            ],
          },
          "body": "पिछले {days_passed} दिनों में रोज़ का औसत {average_per_day} रहा।",
        },
        {
          "id": "t-tmpl.days_left_plan-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.days_left_plan",
            ],
          },
          "body": "{left} {left|day|days} left. Your budgets allow {per_day_left} a day ({budget_left} in all).",
        },
        {
          "id": "t-tmpl.days_left_plan-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.days_left_plan",
            ],
          },
          "body": "{left} din {left|bacha hai|bache hain}. Budget ke hisaab se roz {per_day_left} (kul {budget_left}).",
        },
        {
          "id": "t-tmpl.days_left_plan-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.days_left_plan",
            ],
          },
          "body": "{left} दिन {left|बचा है|बचे हैं}। बजट के हिसाब से रोज़ {per_day_left} (कुल {budget_left})।",
        },
        {
          "id": "t-tmpl.days_left_plan.no_budget-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.days_left_plan.no_budget",
            ],
          },
          "body": "{left} {left|day|days} left in this period. Set limits to see a daily amount.",
        },
        {
          "id": "t-tmpl.days_left_plan.no_budget-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.days_left_plan.no_budget",
            ],
          },
          "body": "Is period mein {left} din {left|bacha hai|bache hain}. Roz ka amount dekhne ke liye limit set karein.",
        },
        {
          "id": "t-tmpl.days_left_plan.no_budget-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.days_left_plan.no_budget",
            ],
          },
          "body": "इस अवधि में {left} दिन {left|बचा है|बचे हैं}। रोज़ की रकम देखने के लिए सीमा सेट करें।",
        },
        {
          "id": "t-tmpl.weekday_weekend.weekend_more-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.weekday_weekend.weekend_more",
            ],
          },
          "body": "You spend more at weekends: {weekend_average} a day against {weekday_average} on weekdays.",
        },
        {
          "id": "t-tmpl.weekday_weekend.weekend_more-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.weekday_weekend.weekend_more",
            ],
          },
          "body": "Weekend pe zyada kharch hota hai: roz {weekend_average}, hafte ke din {weekday_average}.",
        },
        {
          "id": "t-tmpl.weekday_weekend.weekend_more-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.weekday_weekend.weekend_more",
            ],
          },
          "body": "वीकेंड पर ज़्यादा खर्च होता है: रोज़ {weekend_average}, बाकी दिन {weekday_average}।",
        },
        {
          "id": "t-tmpl.weekday_weekend.weekday_more-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.weekday_weekend.weekday_more",
            ],
          },
          "body": "You spend more on weekdays: {weekday_average} a day against {weekend_average} at weekends.",
        },
        {
          "id": "t-tmpl.weekday_weekend.weekday_more-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.weekday_weekend.weekday_more",
            ],
          },
          "body": "Hafte ke din zyada kharch hota hai: roz {weekday_average}, weekend pe {weekend_average}.",
        },
        {
          "id": "t-tmpl.weekday_weekend.weekday_more-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.weekday_weekend.weekday_more",
            ],
          },
          "body": "बाकी दिनों में ज़्यादा खर्च होता है: रोज़ {weekday_average}, वीकेंड पर {weekend_average}।",
        },
        {
          "id": "t-tmpl.weekday_weekend.same-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.weekday_weekend.same",
            ],
          },
          "body": "Weekdays and weekends are about the same: {weekday_average} a day.",
        },
        {
          "id": "t-tmpl.weekday_weekend.same-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.weekday_weekend.same",
            ],
          },
          "body": "Weekend aur baaki din lagbhag barabar: roz {weekday_average}.",
        },
        {
          "id": "t-tmpl.weekday_weekend.same-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.weekday_weekend.same",
            ],
          },
          "body": "वीकेंड और बाकी दिन लगभग बराबर: रोज़ {weekday_average}।",
        },
        {
          "id": "t-tmpl.weekday_weekend-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.weekday_weekend",
            ],
          },
          "body": "Weekdays {weekday_average} a day, weekends {weekend_average}.",
        },
        {
          "id": "t-tmpl.weekday_weekend-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.weekday_weekend",
            ],
          },
          "body": "Hafte ke din roz {weekday_average}, weekend pe {weekend_average}.",
        },
        {
          "id": "t-tmpl.weekday_weekend-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.weekday_weekend",
            ],
          },
          "body": "बाकी दिन रोज़ {weekday_average}, वीकेंड पर {weekend_average}।",
        },
        {
          "id": "t-tmpl.by_account-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.by_account",
            ],
          },
          "body": "Most spending went through {top_account}: {top_amount}.",
        },
        {
          "id": "t-tmpl.by_account-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.by_account",
            ],
          },
          "body": "Sabse zyada kharch {top_account} se hua: {top_amount}.",
        },
        {
          "id": "t-tmpl.by_account-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.by_account",
            ],
          },
          "body": "सबसे ज़्यादा खर्च {top_account} से हुआ: {top_amount}।",
        },
        {
          "id": "t-tmpl.spent_on_words-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.spent_on_words",
            ],
          },
          "body": "{total} across {count} {count|entry|entries} matching “{words}”.",
        },
        {
          "id": "t-tmpl.spent_on_words-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.spent_on_words",
            ],
          },
          "body": "“{words}” wali {count} {count|entry|entries} mein kul {total}.",
        },
        {
          "id": "t-tmpl.spent_on_words-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.spent_on_words",
            ],
          },
          "body": "“{words}” वाली {count} एंट्री में कुल {total}।",
        },
        {
          "id": "t-tmpl.spent_on_words.none-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.spent_on_words.none",
            ],
          },
          "body": "Nothing logged matches “{words}”.",
        },
        {
          "id": "t-tmpl.spent_on_words.none-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.spent_on_words.none",
            ],
          },
          "body": "“{words}” se milti koi entry nahi hai.",
        },
        {
          "id": "t-tmpl.spent_on_words.none-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.spent_on_words.none",
            ],
          },
          "body": "“{words}” से मिलती कोई एंट्री नहीं है।",
        },
        {
          "id": "t-tmpl.logging_gaps-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.logging_gaps",
            ],
          },
          "body": "{count} {count|day|days} with nothing logged: {days}.",
        },
        {
          "id": "t-tmpl.logging_gaps-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.logging_gaps",
            ],
          },
          "body": "{count} din kuch log nahi hua: {days}.",
        },
        {
          "id": "t-tmpl.logging_gaps-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.logging_gaps",
            ],
          },
          "body": "{count} दिन कुछ लॉग नहीं हुआ: {days}।",
        },
        {
          "id": "t-tmpl.logging_gaps.none-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.logging_gaps.none",
            ],
          },
          "body": "You've logged every day so far. Nice.",
        },
        {
          "id": "t-tmpl.logging_gaps.none-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.logging_gaps.none",
            ],
          },
          "body": "Ab tak har din log kiya hai. Badhiya.",
        },
        {
          "id": "t-tmpl.logging_gaps.none-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.logging_gaps.none",
            ],
          },
          "body": "अब तक हर दिन लॉग किया है। बढ़िया।",
        },
        {
          "id": "t-tmpl.no_spend_days-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.no_spend_days",
            ],
          },
          "body": "{count} no-spend {count|day|days} this month so far.",
        },
        {
          "id": "t-tmpl.no_spend_days-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.no_spend_days",
            ],
          },
          "body": "Is mahine ab tak {count} no-spend din.",
        },
        {
          "id": "t-tmpl.no_spend_days-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.no_spend_days",
            ],
          },
          "body": "इस महीने अब तक {count} बिना खर्च वाले दिन।",
        },
        {
          "id": "t-tmpl.no_spend_days.none-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.no_spend_days.none",
            ],
          },
          "body": "No no-spend days marked yet this month.",
        },
        {
          "id": "t-tmpl.no_spend_days.none-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.no_spend_days.none",
            ],
          },
          "body": "Is mahine abhi tak koi no-spend din mark nahi hua.",
        },
        {
          "id": "t-tmpl.no_spend_days.none-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.no_spend_days.none",
            ],
          },
          "body": "इस महीने अभी तक कोई बिना खर्च वाला दिन दर्ज नहीं हुआ।",
        },
        {
          "id": "t-tmpl.streak-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.streak",
            ],
          },
          "body": "{current} {current|day|days} logged in a row. Your best is {longest}.",
        },
        {
          "id": "t-tmpl.streak-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.streak",
            ],
          },
          "body": "Lagatar {current} din log kiya. Sabse lambi streak {longest} din.",
        },
        {
          "id": "t-tmpl.streak-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.streak",
            ],
          },
          "body": "लगातार {current} दिन लॉग किया। सबसे लंबी स्ट्रीक {longest} दिन।",
        },
        {
          "id": "t-tmpl.streak.none-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.streak.none",
            ],
          },
          "body": "No streak right now. Log something today to start one.",
        },
        {
          "id": "t-tmpl.streak.none-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.streak.none",
            ],
          },
          "body": "Abhi koi streak nahi hai. Aaj kuch log karke shuru karein.",
        },
        {
          "id": "t-tmpl.streak.none-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.streak.none",
            ],
          },
          "body": "अभी कोई स्ट्रीक नहीं है। आज कुछ लॉग करके शुरू करें।",
        },
        {
          "id": "t-tmpl.review_waiting-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.review_waiting",
            ],
          },
          "body": "{rows} entries are waiting for review, {ready} ready to save.",
        },
        {
          "id": "t-tmpl.review_waiting-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.review_waiting",
            ],
          },
          "body": "{rows} entries review ke liye ruki hain, {ready} save ke liye taiyaar.",
        },
        {
          "id": "t-tmpl.review_waiting-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.review_waiting",
            ],
          },
          "body": "{rows} एंट्री रिव्यू के लिए रुकी हैं, {ready} सेव के लिए तैयार।",
        },
        {
          "id": "t-tmpl.review_waiting.none-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.review_waiting.none",
            ],
          },
          "body": "Nothing is waiting for review.",
        },
        {
          "id": "t-tmpl.review_waiting.none-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.review_waiting.none",
            ],
          },
          "body": "Review ke liye kuch baaki nahi hai.",
        },
        {
          "id": "t-tmpl.review_waiting.none-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.review_waiting.none",
            ],
          },
          "body": "रिव्यू के लिए कुछ बाकी नहीं है।",
        },
        {
          "id": "t-tmpl.what_learned-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.what_learned",
            ],
          },
          "body": "Penny has learned {count} {count|word|words} from your edits.",
        },
        {
          "id": "t-tmpl.what_learned-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.what_learned",
            ],
          },
          "body": "Penny ne aapke badlaavon se {count} shabd {count|seekha hai|seekhe hain}.",
        },
        {
          "id": "t-tmpl.what_learned-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.what_learned",
            ],
          },
          "body": "Penny ने आपके बदलावों से {count} शब्द {count|सीखा है|सीखे हैं}।",
        },
        {
          "id": "t-tmpl.what_learned.none-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.what_learned.none",
            ],
          },
          "body": "Nothing learned yet. Penny learns when you correct a category or account.",
        },
        {
          "id": "t-tmpl.what_learned.none-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.what_learned.none",
            ],
          },
          "body": "Abhi kuch nahi seekha. Category ya account sudharne par Penny seekhti hai.",
        },
        {
          "id": "t-tmpl.what_learned.none-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.what_learned.none",
            ],
          },
          "body": "अभी कुछ नहीं सीखा। कैटेगरी या खाता सुधारने पर Penny सीखती है।",
        },
        {
          "id": "t-tmpl.month_summary-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.month_summary",
            ],
          },
          "body": "Most went to {top_category} ({top_amount}); {elapsed} of the month has gone.",
        },
        {
          "id": "t-tmpl.month_summary-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.month_summary",
            ],
          },
          "body": "Sabse zyada {top_category} pe gaya ({top_amount}); mahine ka {elapsed} nikal gaya.",
        },
        {
          "id": "t-tmpl.month_summary-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.month_summary",
            ],
          },
          "body": "सबसे ज़्यादा {top_category} पर गया ({top_amount}); महीने का {elapsed} बीत गया।",
        },
        {
          "id": "t-tmpl.can_i_spend.within-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.can_i_spend.within",
            ],
          },
          "body": "That fits: you can still spend {left_today} today.",
        },
        {
          "id": "t-tmpl.can_i_spend.within-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.can_i_spend.within",
            ],
          },
          "body": "Ho jaayega: aaj abhi {left_today} aur kharch kar sakte hain.",
        },
        {
          "id": "t-tmpl.can_i_spend.within-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.can_i_spend.within",
            ],
          },
          "body": "हो जाएगा: आज अभी {left_today} और खर्च कर सकते हैं।",
        },
        {
          "id": "t-tmpl.can_i_spend.over-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.can_i_spend.over",
            ],
          },
          "body": "That's more than the {left_today} left for today.",
        },
        {
          "id": "t-tmpl.can_i_spend.over-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.can_i_spend.over",
            ],
          },
          "body": "Yeh aaj ke bache {left_today} se zyada hai.",
        },
        {
          "id": "t-tmpl.can_i_spend.over-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.can_i_spend.over",
            ],
          },
          "body": "यह आज के बचे {left_today} से ज़्यादा है।",
        },
        {
          "id": "t-tmpl.can_i_spend-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.can_i_spend",
            ],
          },
          "body": "Today's safe-to-spend is {left_today}.",
        },
        {
          "id": "t-tmpl.can_i_spend-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.can_i_spend",
            ],
          },
          "body": "Aaj ka safe-to-spend {left_today} hai.",
        },
        {
          "id": "t-tmpl.can_i_spend-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.can_i_spend",
            ],
          },
          "body": "आज का सुरक्षित खर्च {left_today} है।",
        },
        {
          "id": "t-title.balance_all-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "title.balance_all",
            ],
          },
          "body": "Balances",
        },
        {
          "id": "t-title.balance_all-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "title.balance_all",
            ],
          },
          "body": "Balance",
        },
        {
          "id": "t-title.balance_all-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "title.balance_all",
            ],
          },
          "body": "बैलेंस",
        },
        {
          "id": "t-title.safe_to_spend_today-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "title.safe_to_spend_today",
            ],
          },
          "body": "Safe to spend today",
        },
        {
          "id": "t-title.safe_to_spend_today-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "title.safe_to_spend_today",
            ],
          },
          "body": "Aaj ka safe-to-spend",
        },
        {
          "id": "t-title.safe_to_spend_today-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "title.safe_to_spend_today",
            ],
          },
          "body": "आज का सुरक्षित खर्च",
        },
        {
          "id": "t-title.spend_in_period-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "title.spend_in_period",
            ],
          },
          "body": "Spent",
        },
        {
          "id": "t-title.spend_in_period-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "title.spend_in_period",
            ],
          },
          "body": "Kharch",
        },
        {
          "id": "t-title.spend_in_period-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "title.spend_in_period",
            ],
          },
          "body": "खर्च",
        },
        {
          "id": "t-title.budget_status_category-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "title.budget_status_category",
            ],
          },
          "body": "Budget used",
        },
        {
          "id": "t-title.budget_status_category-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "title.budget_status_category",
            ],
          },
          "body": "Budget use",
        },
        {
          "id": "t-title.budget_status_category-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "title.budget_status_category",
            ],
          },
          "body": "बजट इस्तेमाल",
        },
        {
          "id": "t-title.budget_tight-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "title.budget_tight",
            ],
          },
          "body": "Over pace",
        },
        {
          "id": "t-title.budget_tight-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "title.budget_tight",
            ],
          },
          "body": "Tez kharch",
        },
        {
          "id": "t-title.budget_tight-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "title.budget_tight",
            ],
          },
          "body": "तेज़ खर्च",
        },
        {
          "id": "t-title.budget_health-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "title.budget_health",
            ],
          },
          "body": "Budgets this month",
        },
        {
          "id": "t-title.budget_health-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "title.budget_health",
            ],
          },
          "body": "Is mahine ke budget",
        },
        {
          "id": "t-title.budget_health-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "title.budget_health",
            ],
          },
          "body": "इस महीने के बजट",
        },
        {
          "id": "t-title.where_money_went-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "title.where_money_went",
            ],
          },
          "body": "Where it went",
        },
        {
          "id": "t-title.where_money_went-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "title.where_money_went",
            ],
          },
          "body": "Paisa kahan gaya",
        },
        {
          "id": "t-title.where_money_went-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "title.where_money_went",
            ],
          },
          "body": "पैसा कहाँ गया",
        },
        {
          "id": "t-title.compare_last_month-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "title.compare_last_month",
            ],
          },
          "body": "Last month and this month",
        },
        {
          "id": "t-title.compare_last_month-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "title.compare_last_month",
            ],
          },
          "body": "Pichla aur yeh mahina",
        },
        {
          "id": "t-title.compare_last_month-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "title.compare_last_month",
            ],
          },
          "body": "पिछला और यह महीना",
        },
        {
          "id": "t-title.category_trend-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "title.category_trend",
            ],
          },
          "body": "Month by month",
        },
        {
          "id": "t-title.category_trend-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "title.category_trend",
            ],
          },
          "body": "Mahine dar mahine",
        },
        {
          "id": "t-title.category_trend-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "title.category_trend",
            ],
          },
          "body": "महीने दर महीने",
        },
        {
          "id": "t-title.overspend_why-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "title.overspend_why",
            ],
          },
          "body": "Biggest entries",
        },
        {
          "id": "t-title.overspend_why-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "title.overspend_why",
            ],
          },
          "body": "Sabse bade kharche",
        },
        {
          "id": "t-title.overspend_why-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "title.overspend_why",
            ],
          },
          "body": "सबसे बड़े खर्चे",
        },
        {
          "id": "t-title.biggest_spends-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "title.biggest_spends",
            ],
          },
          "body": "Biggest expenses",
        },
        {
          "id": "t-title.biggest_spends-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "title.biggest_spends",
            ],
          },
          "body": "Sabse bade kharche",
        },
        {
          "id": "t-title.biggest_spends-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "title.biggest_spends",
            ],
          },
          "body": "सबसे बड़े खर्चे",
        },
        {
          "id": "t-title.unusual_spends-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "title.unusual_spends",
            ],
          },
          "body": "Unusual entries",
        },
        {
          "id": "t-title.unusual_spends-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "title.unusual_spends",
            ],
          },
          "body": "Alag entries",
        },
        {
          "id": "t-title.unusual_spends-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "title.unusual_spends",
            ],
          },
          "body": "असामान्य एंट्री",
        },
        {
          "id": "t-title.savings_month-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "title.savings_month",
            ],
          },
          "body": "Saved",
        },
        {
          "id": "t-title.savings_month-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "title.savings_month",
            ],
          },
          "body": "Bachat",
        },
        {
          "id": "t-title.savings_month-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "title.savings_month",
            ],
          },
          "body": "बचत",
        },
        {
          "id": "t-title.savings_trend-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "title.savings_trend",
            ],
          },
          "body": "Saving by month",
        },
        {
          "id": "t-title.savings_trend-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "title.savings_trend",
            ],
          },
          "body": "Mahine ki bachat",
        },
        {
          "id": "t-title.savings_trend-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "title.savings_trend",
            ],
          },
          "body": "महीने की बचत",
        },
        {
          "id": "t-title.daily_average-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "title.daily_average",
            ],
          },
          "body": "Spent per day",
        },
        {
          "id": "t-title.daily_average-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "title.daily_average",
            ],
          },
          "body": "Roz ka kharch",
        },
        {
          "id": "t-title.daily_average-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "title.daily_average",
            ],
          },
          "body": "रोज़ का खर्च",
        },
        {
          "id": "t-title.days_left_plan-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "title.days_left_plan",
            ],
          },
          "body": "Per day left",
        },
        {
          "id": "t-title.days_left_plan-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "title.days_left_plan",
            ],
          },
          "body": "Roz ke liye bacha",
        },
        {
          "id": "t-title.days_left_plan-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "title.days_left_plan",
            ],
          },
          "body": "रोज़ के लिए बचा",
        },
        {
          "id": "t-title.weekday_weekend-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "title.weekday_weekend",
            ],
          },
          "body": "Weekdays and weekends",
        },
        {
          "id": "t-title.weekday_weekend-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "title.weekday_weekend",
            ],
          },
          "body": "Hafte ke din aur weekend",
        },
        {
          "id": "t-title.weekday_weekend-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "title.weekday_weekend",
            ],
          },
          "body": "बाकी दिन और वीकेंड",
        },
        {
          "id": "t-title.by_account-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "title.by_account",
            ],
          },
          "body": "By account",
        },
        {
          "id": "t-title.by_account-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "title.by_account",
            ],
          },
          "body": "Account ke hisaab se",
        },
        {
          "id": "t-title.by_account-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "title.by_account",
            ],
          },
          "body": "खाते के हिसाब से",
        },
        {
          "id": "t-title.spent_on_words-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "title.spent_on_words",
            ],
          },
          "body": "Matching entries",
        },
        {
          "id": "t-title.spent_on_words-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "title.spent_on_words",
            ],
          },
          "body": "Milti entries",
        },
        {
          "id": "t-title.spent_on_words-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "title.spent_on_words",
            ],
          },
          "body": "मिलती एंट्री",
        },
        {
          "id": "t-title.logging_gaps-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "title.logging_gaps",
            ],
          },
          "body": "Days not logged",
        },
        {
          "id": "t-title.logging_gaps-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "title.logging_gaps",
            ],
          },
          "body": "Bina log ke din",
        },
        {
          "id": "t-title.logging_gaps-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "title.logging_gaps",
            ],
          },
          "body": "बिना लॉग के दिन",
        },
        {
          "id": "t-title.no_spend_days-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "title.no_spend_days",
            ],
          },
          "body": "No-spend days",
        },
        {
          "id": "t-title.no_spend_days-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "title.no_spend_days",
            ],
          },
          "body": "No-spend din",
        },
        {
          "id": "t-title.no_spend_days-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "title.no_spend_days",
            ],
          },
          "body": "बिना खर्च वाले दिन",
        },
        {
          "id": "t-title.streak-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "title.streak",
            ],
          },
          "body": "Streak",
        },
        {
          "id": "t-title.streak-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "title.streak",
            ],
          },
          "body": "Streak",
        },
        {
          "id": "t-title.streak-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "title.streak",
            ],
          },
          "body": "स्ट्रीक",
        },
        {
          "id": "t-title.what_learned-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "title.what_learned",
            ],
          },
          "body": "Things Penny learned",
        },
        {
          "id": "t-title.what_learned-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "title.what_learned",
            ],
          },
          "body": "Penny ne kya seekha",
        },
        {
          "id": "t-title.what_learned-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "title.what_learned",
            ],
          },
          "body": "Penny ने क्या सीखा",
        },
        {
          "id": "t-title.month_summary-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "title.month_summary",
            ],
          },
          "body": "Where it went",
        },
        {
          "id": "t-title.month_summary-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "title.month_summary",
            ],
          },
          "body": "Paisa kahan gaya",
        },
        {
          "id": "t-title.month_summary-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "title.month_summary",
            ],
          },
          "body": "पैसा कहाँ गया",
        },
        {
          "id": "t-ask.ASK_PAID_AMOUNT-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "ask.ASK_PAID_AMOUNT",
            ],
          },
          "body": "How much did you pay for {item}?",
        },
        {
          "id": "t-ask.ASK_PAID_AMOUNT-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "ask.ASK_PAID_AMOUNT",
            ],
          },
          "body": "{item} ke liye kitna diya?",
        },
        {
          "id": "t-ask.ASK_PAID_AMOUNT-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "ask.ASK_PAID_AMOUNT",
            ],
          },
          "body": "{item} के लिए कितना दिया?",
        },
        {
          "id": "t-ask.ASK_WHICH_AMOUNT-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "ask.ASK_WHICH_AMOUNT",
            ],
          },
          "body": "Was {item} {a} or {b}?",
        },
        {
          "id": "t-ask.ASK_WHICH_AMOUNT-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "ask.ASK_WHICH_AMOUNT",
            ],
          },
          "body": "{item} {a} tha ya {b}?",
        },
        {
          "id": "t-ask.ASK_WHICH_AMOUNT-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "ask.ASK_WHICH_AMOUNT",
            ],
          },
          "body": "{item} {a} था या {b}?",
        },
        {
          "id": "t-ask.ASK_MISSING_AMOUNT-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "ask.ASK_MISSING_AMOUNT",
            ],
          },
          "body": "How much did you spend on {item}?",
        },
        {
          "id": "t-ask.ASK_MISSING_AMOUNT-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "ask.ASK_MISSING_AMOUNT",
            ],
          },
          "body": "{item} pe kitna kharch hua?",
        },
        {
          "id": "t-ask.ASK_MISSING_AMOUNT-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "ask.ASK_MISSING_AMOUNT",
            ],
          },
          "body": "{item} पर कितना खर्च हुआ?",
        },
        {
          "id": "t-ask.ASK_DIRECTION-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "ask.ASK_DIRECTION",
            ],
          },
          "body": "Did you pay for {item}?",
        },
        {
          "id": "t-ask.ASK_DIRECTION-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "ask.ASK_DIRECTION",
            ],
          },
          "body": "{item} ke paise aapne diye?",
        },
        {
          "id": "t-ask.ASK_DIRECTION-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "ask.ASK_DIRECTION",
            ],
          },
          "body": "{item} के पैसे आपने दिए?",
        },
        {
          "id": "t-ask.ASK_DID_PAY-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "ask.ASK_DID_PAY",
            ],
          },
          "body": "Have you already paid for {item}?",
        },
        {
          "id": "t-ask.ASK_DID_PAY-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "ask.ASK_DID_PAY",
            ],
          },
          "body": "{item} ke paise de diye kya?",
        },
        {
          "id": "t-ask.ASK_DID_PAY-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "ask.ASK_DID_PAY",
            ],
          },
          "body": "क्या {item} के पैसे दे दिए?",
        },
        {
          "id": "t-ask.ASK_UNIT_OR_TOTAL-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "ask.ASK_UNIT_OR_TOTAL",
            ],
          },
          "body": "Was {price} for each {item} or the total?",
        },
        {
          "id": "t-ask.ASK_UNIT_OR_TOTAL-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "ask.ASK_UNIT_OR_TOTAL",
            ],
          },
          "body": "{price} ek {item} ka tha ya total?",
        },
        {
          "id": "t-ask.ASK_UNIT_OR_TOTAL-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "ask.ASK_UNIT_OR_TOTAL",
            ],
          },
          "body": "{price} एक {item} का था या कुल?",
        },
        {
          "id": "t-ask.ASK_WHICH_ENTRY-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "ask.ASK_WHICH_ENTRY",
            ],
          },
          "body": "Which one?",
        },
        {
          "id": "t-ask.ASK_WHICH_ENTRY-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "ask.ASK_WHICH_ENTRY",
            ],
          },
          "body": "Kaunsa wala?",
        },
        {
          "id": "t-ask.ASK_WHICH_ENTRY-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "ask.ASK_WHICH_ENTRY",
            ],
          },
          "body": "कौन सा?",
        },
        {
          "id": "t-chip.paid-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "chip.paid",
            ],
          },
          "body": "Paid {a}",
        },
        {
          "id": "t-chip.paid-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "chip.paid",
            ],
          },
          "body": "{a} diye",
        },
        {
          "id": "t-chip.paid-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "chip.paid",
            ],
          },
          "body": "{a} दिए",
        },
        {
          "id": "t-chip.paid_different-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "chip.paid_different",
            ],
          },
          "body": "Paid a different amount",
        },
        {
          "id": "t-chip.paid_different-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "chip.paid_different",
            ],
          },
          "body": "Alag amount diya",
        },
        {
          "id": "t-chip.paid_different-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "chip.paid_different",
            ],
          },
          "body": "अलग रकम दी",
        },
        {
          "id": "t-chip.not_paid-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "chip.not_paid",
            ],
          },
          "body": "Didn't pay",
        },
        {
          "id": "t-chip.not_paid-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "chip.not_paid",
            ],
          },
          "body": "Nahi diya",
        },
        {
          "id": "t-chip.not_paid-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "chip.not_paid",
            ],
          },
          "body": "नहीं दिया",
        },
        {
          "id": "t-chip.savings-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "chip.savings",
            ],
          },
          "body": "How much did I save?",
        },
        {
          "id": "t-chip.savings-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "chip.savings",
            ],
          },
          "body": "Kitna bachaya?",
        },
        {
          "id": "t-chip.savings-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "chip.savings",
            ],
          },
          "body": "कितना बचाया?",
        },
        {
          "id": "t-refuse.advice-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "refuse.advice",
            ],
          },
          "body": "I can't recommend investments. I can show how much you invest each month or what you can set aside.",
        },
        {
          "id": "t-refuse.advice-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "refuse.advice",
            ],
          },
          "body":
            "Investment ki salah yahan nahi milti. Har mahine kitna invest hota hai ya kitna bachaya ja sakta hai, woh dekh sakte hain.",
        },
        {
          "id": "t-refuse.advice-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "refuse.advice",
            ],
          },
          "body": "यहाँ निवेश की सलाह नहीं मिलती। हर महीने कितना निवेश होता है या कितना बचाया जा सकता है, वह देख सकते हैं।",
        },
        {
          "id": "t-refuse.move_money-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "refuse.move_money",
            ],
          },
          "body": "I can't move money. Want me to log it once you've paid?",
        },
        {
          "id": "t-refuse.move_money-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "refuse.move_money",
            ],
          },
          "body": "Yahan se paise nahi bheje ja sakte. Pay karne ke baad log kar dein?",
        },
        {
          "id": "t-refuse.move_money-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "refuse.move_money",
            ],
          },
          "body": "यहाँ से पैसे नहीं भेजे जा सकते। भुगतान के बाद इसे लॉग कर दें?",
        },
        {
          "id": "t-refuse.non_money-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "refuse.non_money",
            ],
          },
          "body": "I'm here for your money in Penny Pulse. Try 'where did my money go this month'.",
        },
        {
          "id": "t-refuse.non_money-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "refuse.non_money",
            ],
          },
          "body": "Penny Pulse mein sirf aapke paison ki baat hoti hai. Try karein: 'is mahine paisa kahan gaya'.",
        },
        {
          "id": "t-refuse.non_money-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "refuse.non_money",
            ],
          },
          "body": "Penny Pulse में सिर्फ़ आपके पैसों की बात होती है। आज़माएँ: 'इस महीने पैसा कहाँ गया'।",
        },
        {
          "id": "t-refuse.other_person-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "refuse.other_person",
            ],
          },
          "body": "I only know what's logged on this phone.",
        },
        {
          "id": "t-refuse.other_person-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "refuse.other_person",
            ],
          },
          "body": "Sirf is phone pe log ki gayi entries ki jaankari hai.",
        },
        {
          "id": "t-refuse.other_person-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "refuse.other_person",
            ],
          },
          "body": "सिर्फ़ इस फ़ोन पर लॉग की गई एंट्री की जानकारी है।",
        },
        {
          "id": "t-reply.chitchat-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "reply.chitchat",
            ],
          },
          "body": "Hi! Tell me what you spent, or ask about your money.",
        },
        {
          "id": "t-reply.chitchat-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "reply.chitchat",
            ],
          },
          "body": "Hi! Batayein kya kharch kiya, ya paison ke baare mein poochhein.",
        },
        {
          "id": "t-reply.chitchat-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "reply.chitchat",
            ],
          },
          "body": "नमस्ते! बताइए क्या खर्च किया, या पैसों के बारे में पूछिए।",
        },
        {
          "id": "t-reply.not_a_log-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "reply.not_a_log",
            ],
          },
          "body": "Okay, nothing to log.",
        },
        {
          "id": "t-reply.not_a_log-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "reply.not_a_log",
            ],
          },
          "body": "Theek hai, kuch log nahi kiya.",
        },
        {
          "id": "t-reply.not_a_log-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "reply.not_a_log",
            ],
          },
          "body": "ठीक है, कुछ लॉग नहीं किया।",
        },
        {
          "id": "t-reply.unclear-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "reply.unclear",
            ],
          },
          "body": "I didn't get that. Try 'auto 250' or ask a question.",
        },
        {
          "id": "t-reply.unclear-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "reply.unclear",
            ],
          },
          "body": "Samajh nahi aaya. 'auto 250' likh kar dekhein ya koi sawaal poochhein.",
        },
        {
          "id": "t-reply.unclear-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "reply.unclear",
            ],
          },
          "body": "समझ नहीं आया। 'auto 250' लिखकर देखें या कोई सवाल पूछें।",
        },
        {
          "id": "t-reply.cant_answer_yet-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "reply.cant_answer_yet",
            ],
          },
          "body": "I can't answer that yet.",
        },
        {
          "id": "t-reply.cant_answer_yet-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "reply.cant_answer_yet",
            ],
          },
          "body": "Iska jawab abhi nahi mil sakta.",
        },
        {
          "id": "t-reply.cant_answer_yet-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "reply.cant_answer_yet",
            ],
          },
          "body": "इसका जवाब अभी नहीं मिल सकता।",
        },
        {
          "id": "t-reply.not_yet-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "reply.not_yet",
            ],
          },
          "body": "I can't do that from chat yet.",
        },
        {
          "id": "t-reply.not_yet-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "reply.not_yet",
            ],
          },
          "body": "Yeh abhi chat se nahi hota.",
        },
        {
          "id": "t-reply.not_yet-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "reply.not_yet",
            ],
          },
          "body": "यह अभी चैट से नहीं होता।",
        },
        {
          "id": "t-reply.unlock-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "reply.unlock",
            ],
          },
          "body": "Unlock to see that.",
        },
        {
          "id": "t-reply.unlock-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "reply.unlock",
            ],
          },
          "body": "Dekhne ke liye unlock karein.",
        },
        {
          "id": "t-reply.unlock-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "reply.unlock",
            ],
          },
          "body": "देखने के लिए अनलॉक करें।",
        },
        {
          "id": "t-reply.no_data-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "reply.no_data",
            ],
          },
          "body": "No entries for that period yet.",
        },
        {
          "id": "t-reply.no_data-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "reply.no_data",
            ],
          },
          "body": "Us period mein abhi koi entry nahi hai.",
        },
        {
          "id": "t-reply.no_data-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "reply.no_data",
            ],
          },
          "body": "उस अवधि में अभी कोई एंट्री नहीं है।",
        },
        {
          "id": "t-reply.no_budget-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "reply.no_budget",
            ],
          },
          "body": "There's no budget for that yet. Set limits on the Budget page.",
        },
        {
          "id": "t-reply.no_budget-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "reply.no_budget",
            ],
          },
          "body": "Iske liye abhi koi budget nahi hai. Budget page pe limit set karein.",
        },
        {
          "id": "t-reply.no_budget-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "reply.no_budget",
            ],
          },
          "body": "इसके लिए अभी कोई बजट नहीं है। बजट पेज पर लिमिट सेट करें।",
        },
        {
          "id": "t-reply.step_failed-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "reply.step_failed",
            ],
          },
          "body": "I couldn't work that out just now. Please try again.",
        },
        {
          "id": "t-reply.step_failed-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "reply.step_failed",
            ],
          },
          "body": "Abhi iska hisaab nahi ho paaya. Dobara try karein.",
        },
        {
          "id": "t-reply.step_failed-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "reply.step_failed",
            ],
          },
          "body": "अभी इसका हिसाब नहीं हो पाया। फिर से कोशिश करें।",
        },
        {
          "id": "t-reply.explain_unavailable-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "reply.explain_unavailable",
            ],
          },
          "body": "Here are the numbers. Penny's explanation needs Penny cloud.",
        },
        {
          "id": "t-reply.explain_unavailable-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "reply.explain_unavailable",
            ],
          },
          "body": "Yeh rahe numbers. Penny ki explanation ke liye Penny cloud chahiye.",
        },
        {
          "id": "t-reply.explain_unavailable-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "reply.explain_unavailable",
            ],
          },
          "body": "ये रहे आंकड़े। Penny की व्याख्या के लिए Penny cloud चाहिए।",
        },
        {
          "id": "t-reply.no_advice-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "reply.no_advice",
            ],
          },
          "body": "Penny explains your numbers; it doesn't recommend investments.",
        },
        {
          "id": "t-reply.no_advice-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "reply.no_advice",
            ],
          },
          "body": "Yahan sirf aapke numbers samjhaaye jaate hain; investment ki salah nahi di jaati.",
        },
        {
          "id": "t-reply.no_advice-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "reply.no_advice",
            ],
          },
          "body": "यहाँ सिर्फ़ आपके आंकड़े समझाए जाते हैं; निवेश की सलाह नहीं दी जाती।",
        },
        {
          "id": "t-suggest.1-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "suggest.1",
            ],
          },
          "body": "Where did my money go this month?",
        },
        {
          "id": "t-suggest.1-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "suggest.1",
            ],
          },
          "body": "Is mahine paisa kahan gaya?",
        },
        {
          "id": "t-suggest.1-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "suggest.1",
            ],
          },
          "body": "इस महीने पैसा कहाँ गया?",
        },
        {
          "id": "t-suggest.2-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "suggest.2",
            ],
          },
          "body": "How much can I spend today?",
        },
        {
          "id": "t-suggest.2-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "suggest.2",
            ],
          },
          "body": "Aaj kitna kharch kar sakte hain?",
        },
        {
          "id": "t-suggest.2-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "suggest.2",
            ],
          },
          "body": "आज कितना खर्च कर सकते हैं?",
        },
        {
          "id": "t-suggest.3-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "suggest.3",
            ],
          },
          "body": "How much is left in my food budget?",
        },
        {
          "id": "t-suggest.3-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "suggest.3",
            ],
          },
          "body": "Food budget kitna bacha?",
        },
        {
          "id": "t-suggest.3-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "suggest.3",
            ],
          },
          "body": "खाने का बजट कितना बचा?",
        },
        {
          "id": "t-note.not_paid-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "note.not_paid",
            ],
          },
          "body": "Not logged: {item} (not paid).",
        },
        {
          "id": "t-note.not_paid-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "note.not_paid",
            ],
          },
          "body": "Log nahi kiya: {item} (paise nahi diye).",
        },
        {
          "id": "t-note.not_paid-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "note.not_paid",
            ],
          },
          "body": "लॉग नहीं किया: {item} (पैसे नहीं दिए)।",
        },
        {
          "id": "t-note.waiting-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "note.waiting",
            ],
          },
          "body": "This doesn't include {n|the entry|the # entries} waiting to be saved.",
        },
        {
          "id": "t-note.waiting-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "note.waiting",
            ],
          },
          "body": "Ismein save hone wali {n} {n|entry shaamil nahi hai|entries shaamil nahi hain}.",
        },
        {
          "id": "t-note.waiting-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "note.waiting",
            ],
          },
          "body": "इसमें सेव होने वाली {n} एंट्री शामिल नहीं {n|है|हैं}।",
        },
      ],
    },
  },
};
